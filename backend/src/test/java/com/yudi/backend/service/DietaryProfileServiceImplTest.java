package com.yudi.backend.service;

import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.dto.dietary.UpdateDietaryProfileRequest;
import com.yudi.backend.entity.UserDietaryProfile;
import com.yudi.backend.exception.BusinessException;
import com.yudi.backend.mapper.UserDietaryProfileMapper;
import com.yudi.backend.service.impl.DietaryProfileServiceImpl;
import com.yudi.backend.vo.dietary.DietaryProfileVO;
import com.yudi.backend.vo.dietary.MergedDietaryConstraintsVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DietaryProfileServiceImplTest {

    @Mock
    private UserDietaryProfileMapper dietaryProfileMapper;

    private DietaryProfileServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new DietaryProfileServiceImpl(dietaryProfileMapper);
    }

    @Test
    void updateProfileShouldValidateAndNormalizeFields() {
        BusinessException badGoal = assertThrows(BusinessException.class,
                () -> service.updateProfile(1L, new UpdateDietaryProfileRequest(
                        null, null, null, null, null, "UNKNOWN_GOAL", 1800)));
        assertEquals(ErrorCode.PARAMETER_INVALID.getCode(), badGoal.getCode());

        BusinessException badCal = assertThrows(BusinessException.class,
                () -> service.updateProfile(1L, new UpdateDietaryProfileRequest(
                        null, null, null, null, null, "FAT_LOSS", 300)));
        assertEquals(ErrorCode.PARAMETER_INVALID.getCode(), badCal.getCode());

        UserDietaryProfile existing = new UserDietaryProfile();
        existing.setId(5L);
        existing.setUserId(1L);
        when(dietaryProfileMapper.selectOne(any())).thenReturn(existing);
        when(dietaryProfileMapper.updateById(any(UserDietaryProfile.class))).thenReturn(1);
        when(dietaryProfileMapper.selectById(5L)).thenReturn(existing);

        DietaryProfileVO vo = service.updateProfile(1L, new UpdateDietaryProfileRequest(
                List.of(" 花生 ", "花生", "", "海鲜"),
                List.of("香菜 ", " 香菜"),
                List.of("清真"),
                List.of("微辣"),
                List.of("油炸"),
                "fat_loss",
                1600
        ));

        assertEquals(List.of("花生", "海鲜"), vo.allergens());
        assertEquals(List.of("香菜"), vo.dislikedIngredients());
        assertEquals("FAT_LOSS", vo.healthGoal());
        assertEquals(1600, vo.dailyCalorieTarget());
    }

    @Test
    void mergeConstraintsForUsersShouldComputeStrictUnionAndGoalDistribution() {
        MergedDietaryConstraintsVO empty = service.mergeConstraintsForUsers(List.of());
        assertTrue(empty.allergens().isEmpty());
        assertNull(empty.averageCalorieTarget());

        UserDietaryProfile p1 = new UserDietaryProfile();
        p1.setUserId(1L);
        p1.setAllergens(List.of("花生", "海鲜"));
        p1.setDislikedIngredients(List.of("香菜"));
        p1.setDietaryRestrictions(List.of());
        p1.setTastePreferences(List.of("清淡"));
        p1.setAvoidedCookingMethods(List.of("油炸"));
        p1.setHealthGoal("FAT_LOSS");
        p1.setDailyCalorieTarget(1600);

        UserDietaryProfile p2 = new UserDietaryProfile();
        p2.setUserId(2L);
        p2.setAllergens(List.of("海鲜", "乳制品"));
        p2.setDislikedIngredients(List.of("香菜", "折耳根"));
        p2.setDietaryRestrictions(List.of("无猪肉"));
        p2.setTastePreferences(List.of("微辣", "清淡"));
        p2.setAvoidedCookingMethods(List.of("爆炒"));
        p2.setHealthGoal("MUSCLE_GAIN");
        p2.setDailyCalorieTarget(2400);

        when(dietaryProfileMapper.selectList(any())).thenReturn(List.of(p1, p2));

        MergedDietaryConstraintsVO merged = service.mergeConstraintsForUsers(List.of(1L, 2L, 1L));
        assertEquals(List.of("花生", "海鲜", "乳制品"), merged.allergens());
        assertEquals(List.of("香菜", "折耳根"), merged.dislikedIngredients());
        assertEquals(List.of("无猪肉"), merged.dietaryRestrictions());
        assertEquals(List.of("清淡", "微辣"), merged.tastePreferences());
        assertEquals(List.of("油炸", "爆炒"), merged.avoidedCookingMethods());
        assertEquals(1L, merged.healthGoalDistribution().get("FAT_LOSS"));
        assertEquals(1L, merged.healthGoalDistribution().get("MUSCLE_GAIN"));
        assertEquals(2000, merged.averageCalorieTarget());
    }
}
