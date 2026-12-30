package com.yudi.backend.service;

import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.dto.space.CreateSpaceRequest;
import com.yudi.backend.dto.space.JoinSpaceRequest;
import com.yudi.backend.dto.space.TransferOwnerRequest;
import com.yudi.backend.dto.space.UpdateSpaceRequest;
import com.yudi.backend.entity.FridgeSpace;
import com.yudi.backend.entity.SpaceMember;
import com.yudi.backend.exception.BusinessException;
import com.yudi.backend.mapper.FridgeSpaceMapper;
import com.yudi.backend.mapper.SpaceMemberMapper;
import com.yudi.backend.mapper.SysUserMapper;
import com.yudi.backend.service.impl.SpaceServiceImpl;
import com.yudi.backend.vo.space.SpaceVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SpaceServiceImplTest {

    @Mock
    private FridgeSpaceMapper fridgeSpaceMapper;

    @Mock
    private SpaceMemberMapper spaceMemberMapper;

    @Mock
    private SysUserMapper sysUserMapper;

    @Mock
    private DietaryProfileService dietaryProfileService;

    @Mock
    private FamilyMemberService familyMemberService;

    private SpacePermissionService spacePermissionService;
    private SpaceServiceImpl spaceService;

    @BeforeEach
    void setUp() {
        spacePermissionService = new SpacePermissionService(fridgeSpaceMapper, spaceMemberMapper);
        spaceService = new SpaceServiceImpl(
                fridgeSpaceMapper,
                spaceMemberMapper,
                sysUserMapper,
                spacePermissionService,
                dietaryProfileService,
                familyMemberService
        );
    }

    @Test
    void createSpaceShouldValidateThresholdsAndInsertOwner() {
        BusinessException badThreshold = assertThrows(BusinessException.class,
                () -> spaceService.createSpace(1L, new CreateSpaceRequest("302宿舍", "DORM", null, 3, 5, false)));
        assertEquals(ErrorCode.PARAMETER_INVALID.getCode(), badThreshold.getCode());

        FridgeSpace savedSpace = new FridgeSpace();
        savedSpace.setId(100L);
        savedSpace.setSpaceName("302宿舍");
        savedSpace.setSpaceType("DORM");
        savedSpace.setOwnerId(1L);
        savedSpace.setInviteCode("AB12CD");
        savedSpace.setZonesJson(List.of("FRIDGE", "FREEZER", "PANTRY"));
        savedSpace.setNoticeDays(7);
        savedSpace.setUrgentDays(3);
        savedSpace.setEmailAlertEnabled(false);
        savedSpace.setStatus(1);

        when(fridgeSpaceMapper.selectCount(any())).thenReturn(0L);
        when(fridgeSpaceMapper.insert(any(FridgeSpace.class))).thenAnswer(inv -> {
            FridgeSpace s = inv.getArgument(0);
            s.setId(100L);
            return 1;
        });
        when(spaceMemberMapper.insert(any(SpaceMember.class))).thenReturn(1);
        when(fridgeSpaceMapper.selectById(100L)).thenReturn(savedSpace);

        SpaceVO vo = spaceService.createSpace(1L, new CreateSpaceRequest("302宿舍", "DORM", null, 7, 3, false));
        assertEquals(100L, vo.id());
        assertEquals("OWNER", vo.myRole());
        assertEquals(1L, vo.memberCount());
        verify(familyMemberService).ensureMeProfile(100L, 1L);
    }

    @Test
    void joinSpaceShouldHandleExpiredDuplicateAndValidInviteCode() {
        when(fridgeSpaceMapper.selectOne(any())).thenReturn(null);
        BusinessException invalidEx = assertThrows(BusinessException.class,
                () -> spaceService.joinSpace(2L, new JoinSpaceRequest("NONE01")));
        assertEquals(ErrorCode.INVITE_CODE_INVALID.getCode(), invalidEx.getCode());

        FridgeSpace expiredSpace = activeSpace(100L, 1L);
        expiredSpace.setInviteCodeExpiresAt(OffsetDateTime.now(ZoneId.of("Asia/Shanghai")).minusHours(1));
        when(fridgeSpaceMapper.selectOne(any())).thenReturn(expiredSpace);
        BusinessException expiredEx = assertThrows(BusinessException.class,
                () -> spaceService.joinSpace(2L, new JoinSpaceRequest("AB12CD")));
        assertEquals(ErrorCode.INVITE_CODE_EXPIRED.getCode(), expiredEx.getCode());

        FridgeSpace validSpace = activeSpace(100L, 1L);
        validSpace.setInviteCodeExpiresAt(OffsetDateTime.now(ZoneId.of("Asia/Shanghai")).plusDays(3));
        when(fridgeSpaceMapper.selectOne(any())).thenReturn(validSpace);

        SpaceMember existingMember = new SpaceMember();
        existingMember.setId(11L);
        existingMember.setSpaceId(100L);
        existingMember.setUserId(2L);
        existingMember.setMemberRole("MEMBER");
        when(spaceMemberMapper.selectOne(any())).thenReturn(existingMember);

        BusinessException dupEx = assertThrows(BusinessException.class,
                () -> spaceService.joinSpace(2L, new JoinSpaceRequest("ab12cd")));
        assertEquals(ErrorCode.ALREADY_SPACE_MEMBER.getCode(), dupEx.getCode());

        when(spaceMemberMapper.selectOne(any())).thenReturn(null);
        when(spaceMemberMapper.insert(any(SpaceMember.class))).thenReturn(1);
        when(spaceMemberMapper.selectCount(any())).thenReturn(2L);

        SpaceVO joined = spaceService.joinSpace(2L, new JoinSpaceRequest("ab12cd"));
        assertEquals("MEMBER", joined.myRole());
        assertEquals(2L, joined.memberCount());
    }

    @Test
    void permissionBoundaryShouldBlockNonMemberAndNonOwner() {
        when(fridgeSpaceMapper.selectById(999L)).thenReturn(null);
        BusinessException notFoundEx = assertThrows(BusinessException.class,
                () -> spaceService.getSpaceDetail(999L, 1L));
        assertEquals(ErrorCode.SPACE_NOT_FOUND.getCode(), notFoundEx.getCode());

        FridgeSpace space = activeSpace(100L, 1L);
        when(fridgeSpaceMapper.selectById(100L)).thenReturn(space);
        when(spaceMemberMapper.selectOne(any())).thenReturn(null);

        BusinessException nonMemberEx = assertThrows(BusinessException.class,
                () -> spaceService.getSpaceDetail(100L, 99L));
        assertEquals(ErrorCode.SPACE_NO_PERMISSION.getCode(), nonMemberEx.getCode());

        SpaceMember normalMember = new SpaceMember();
        normalMember.setId(12L);
        normalMember.setSpaceId(100L);
        normalMember.setUserId(2L);
        normalMember.setMemberRole("MEMBER");
        when(spaceMemberMapper.selectOne(any())).thenReturn(normalMember);

        BusinessException nonOwnerEx = assertThrows(BusinessException.class,
                () -> spaceService.updateSpace(100L, 2L, new UpdateSpaceRequest("改名", null, null, null, null, null)));
        assertEquals(ErrorCode.SPACE_NO_PERMISSION.getCode(), nonOwnerEx.getCode());
    }

    @Test
    void ownerCannotLeaveWithOtherMembersAndTransferOwnerShouldSwapRoles() {
        FridgeSpace space = activeSpace(100L, 1L);
        SpaceMember ownerMember = new SpaceMember();
        ownerMember.setId(10L);
        ownerMember.setSpaceId(100L);
        ownerMember.setUserId(1L);
        ownerMember.setMemberRole("OWNER");

        SpaceMember normalMember = new SpaceMember();
        normalMember.setId(20L);
        normalMember.setSpaceId(100L);
        normalMember.setUserId(2L);
        normalMember.setMemberRole("MEMBER");

        when(fridgeSpaceMapper.selectById(100L)).thenReturn(space);
        when(spaceMemberMapper.selectOne(any())).thenReturn(ownerMember);
        when(spaceMemberMapper.selectCount(any())).thenReturn(2L);

        BusinessException ownerLeaveEx = assertThrows(BusinessException.class,
                () -> spaceService.removeOrLeaveMember(100L, 1L, 1L));
        assertEquals(ErrorCode.SPACE_OWNER_CANNOT_LEAVE.getCode(), ownerLeaveEx.getCode());

        when(spaceMemberMapper.selectOne(any())).thenReturn(ownerMember, ownerMember, normalMember);
        when(fridgeSpaceMapper.updateById(any(FridgeSpace.class))).thenReturn(1);
        when(spaceMemberMapper.updateById(any(SpaceMember.class))).thenReturn(1);

        spaceService.transferOwner(100L, 1L, new TransferOwnerRequest(2L));

        ArgumentCaptor<SpaceMember> memberCaptor = ArgumentCaptor.forClass(SpaceMember.class);
        verify(spaceMemberMapper, times(2)).updateById(memberCaptor.capture());
        List<SpaceMember> updates = memberCaptor.getAllValues();
        assertEquals("MEMBER", updates.get(0).getMemberRole());
        assertEquals("OWNER", updates.get(1).getMemberRole());
    }

    private static FridgeSpace activeSpace(Long id, Long ownerId) {
        FridgeSpace space = new FridgeSpace();
        space.setId(id);
        space.setSpaceName("温馨小家");
        space.setSpaceType("FAMILY");
        space.setOwnerId(ownerId);
        space.setInviteCode("AB12CD");
        space.setNoticeDays(7);
        space.setUrgentDays(3);
        space.setStatus(1);
        return space;
    }
}
