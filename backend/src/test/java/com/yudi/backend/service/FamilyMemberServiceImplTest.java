package com.yudi.backend.service;

import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.dto.dietary.UpdateDietaryProfileRequest;
import com.yudi.backend.dto.space.SaveFamilyMemberRequest;
import com.yudi.backend.entity.FamilyMemberProfile;
import com.yudi.backend.entity.FridgeSpace;
import com.yudi.backend.entity.SysUser;
import com.yudi.backend.exception.BusinessException;
import com.yudi.backend.mapper.FamilyMemberProfileMapper;
import com.yudi.backend.mapper.SysUserMapper;
import com.yudi.backend.service.impl.FamilyMemberServiceImpl;
import com.yudi.backend.vo.dietary.DietaryProfileVO;
import com.yudi.backend.vo.dietary.MergedDietaryConstraintsVO;
import com.yudi.backend.vo.space.FamilyMemberProfileVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FamilyMemberServiceImplTest {

    @Mock
    private FamilyMemberProfileMapper familyMemberProfileMapper;

    @Mock
    private SysUserMapper sysUserMapper;

    @Mock
    private SpacePermissionService spacePermissionService;

    @Mock
    private DietaryProfileService dietaryProfileService;

    private FamilyMemberServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new FamilyMemberServiceImpl(
                familyMemberProfileMapper, sysUserMapper, spacePermissionService, dietaryProfileService);
        lenient().when(spacePermissionService.requireMember(10L, 1L)).thenReturn(new FridgeSpace());
    }

    @Test
    void listProfilesShouldLazyInitMeWhenSpaceHasNoProfiles() {
        when(familyMemberProfileMapper.selectList(any())).thenReturn(List.of());
        when(familyMemberProfileMapper.selectOne(any())).thenReturn(null);

        SysUser user = new SysUser();
        user.setId(1L);
        user.setNickname("小宇");
        when(sysUserMapper.selectById(1L)).thenReturn(user);
        when(dietaryProfileService.getOrCreateProfile(1L)).thenReturn(new DietaryProfileVO(
                5L, 1L, List.of("花生"), List.of("香菜"), List.of(), List.of("清淡"), List.of(),
                "FAT_LOSS", null, OffsetDateTime.now()));
        when(familyMemberProfileMapper.insert(any(FamilyMemberProfile.class))).thenAnswer(inv -> {
            FamilyMemberProfile p = inv.getArgument(0);
            p.setId(101L);
            return 1;
        });

        List<FamilyMemberProfileVO> list = service.listProfiles(10L, 1L);
        assertEquals(1, list.size());
        assertTrue(list.get(0).isMe());
        assertEquals("小宇", list.get(0).nickname());
        assertEquals(1650, list.get(0).dailyCalorieTarget());
        assertEquals(List.of("花生"), list.get(0).allergens());
    }

    @Test
    void createUpdateDeleteShouldSupportGoalCalorieDefaultsSyncMeAndRejectDeletingMe() {
        when(familyMemberProfileMapper.insert(any(FamilyMemberProfile.class))).thenAnswer(inv -> {
            FamilyMemberProfile p = inv.getArgument(0);
            p.setId(202L);
            return 1;
        });

        FamilyMemberProfileVO created = service.createProfile(10L, 1L, new SaveFamilyMemberRequest(
                "妈妈", List.of(" 海鲜 ", "海鲜"), List.of("辛辣"), "LIGHT", null));
        assertFalse(created.isMe());
        assertEquals(1850, created.dailyCalorieTarget());
        assertEquals(List.of("海鲜"), created.allergens());

        // 更新 is_me 档案应保留原有口味/饮食限制并回写 UserDietaryProfile
        FamilyMemberProfile meEntity = new FamilyMemberProfile();
        meEntity.setId(101L);
        meEntity.setSpaceId(10L);
        meEntity.setLinkedUserId(1L);
        meEntity.setIsMe(true);
        when(familyMemberProfileMapper.selectById(101L)).thenReturn(meEntity);
        when(familyMemberProfileMapper.updateById(any(FamilyMemberProfile.class))).thenReturn(1);
        when(dietaryProfileService.getOrCreateProfile(1L)).thenReturn(new DietaryProfileVO(
                5L, 1L, List.of(), List.of(), List.of("不吃猪肉"), List.of("清淡"), List.of("油炸"),
                "BALANCED", 2000, OffsetDateTime.now()));

        FamilyMemberProfileVO updatedMe = service.updateProfile(10L, 101L, 1L,
                new SaveFamilyMemberRequest("小宇本人", List.of("虾蟹"), List.of("折耳根"), "MUSCLE_GAIN", null));
        assertEquals(2400, updatedMe.dailyCalorieTarget());

        ArgumentCaptor<UpdateDietaryProfileRequest> syncCaptor =
                ArgumentCaptor.forClass(UpdateDietaryProfileRequest.class);
        verify(dietaryProfileService).updateProfile(eq(1L), syncCaptor.capture());
        assertEquals(List.of("不吃猪肉"), syncCaptor.getValue().dietaryRestrictions());
        assertEquals(List.of("清淡"), syncCaptor.getValue().tastePreferences());
        assertEquals(List.of("虾蟹"), syncCaptor.getValue().allergens());

        // 禁止删除本人档案
        BusinessException delMeEx = assertThrows(BusinessException.class,
                () -> service.deleteProfile(10L, 101L, 1L));
        assertEquals(ErrorCode.OPERATION_FAILED.getCode(), delMeEx.getCode());

        // 允许删除非本人成员
        FamilyMemberProfile memberEntity = new FamilyMemberProfile();
        memberEntity.setId(202L);
        memberEntity.setSpaceId(10L);
        memberEntity.setIsMe(false);
        when(familyMemberProfileMapper.selectById(202L)).thenReturn(memberEntity);
        when(familyMemberProfileMapper.deleteById(202L)).thenReturn(1);
        service.deleteProfile(10L, 202L, 1L);
        verify(familyMemberProfileMapper).deleteById(202L);
    }

    @Test
    void mergeAndCrossSpaceAccessShouldRejectUnauthorizedSpace() {
        FamilyMemberProfile otherSpaceMember = new FamilyMemberProfile();
        otherSpaceMember.setId(303L);
        otherSpaceMember.setSpaceId(99L);
        otherSpaceMember.setIsMe(false);
        when(familyMemberProfileMapper.selectById(303L)).thenReturn(otherSpaceMember);

        BusinessException crossSpaceUpdate = assertThrows(BusinessException.class,
                () -> service.updateProfile(10L, 303L, 1L,
                        new SaveFamilyMemberRequest("外空间", List.of(), List.of(), "BALANCED", 2000)));
        assertEquals(ErrorCode.SPACE_NO_PERMISSION.getCode(), crossSpaceUpdate.getCode());

        FamilyMemberProfile m1 = new FamilyMemberProfile();
        m1.setId(101L);
        m1.setSpaceId(10L);
        m1.setAllergens(List.of("花生"));
        m1.setDislikedIngredients(List.of("香菜"));
        m1.setHealthGoal("FAT_LOSS");
        m1.setDailyCalorieTarget(1650);

        FamilyMemberProfile m2 = new FamilyMemberProfile();
        m2.setId(202L);
        m2.setSpaceId(10L);
        m2.setAllergens(List.of("花生", "虾蟹"));
        m2.setDislikedIngredients(List.of("苦瓜"));
        m2.setHealthGoal("BALANCED");
        m2.setDailyCalorieTarget(2000);

        when(familyMemberProfileMapper.selectByIds(List.of(101L, 202L))).thenReturn(List.of(m1, m2));
        MergedDietaryConstraintsVO merged = service.mergeConstraintsByProfileIds(10L, List.of(101L, 202L));
        assertEquals(List.of("花生", "虾蟹"), merged.allergens());
        assertEquals(List.of("香菜", "苦瓜"), merged.dislikedIngredients());
        assertEquals(1825, merged.averageCalorieTarget());

        when(familyMemberProfileMapper.selectByIds(List.of(101L, 303L))).thenReturn(List.of(m1, otherSpaceMember));
        BusinessException crossSpaceMerge = assertThrows(BusinessException.class,
                () -> service.mergeConstraintsByProfileIds(10L, List.of(101L, 303L)));
        assertEquals(ErrorCode.SPACE_NO_PERMISSION.getCode(), crossSpaceMerge.getCode());
    }
}
