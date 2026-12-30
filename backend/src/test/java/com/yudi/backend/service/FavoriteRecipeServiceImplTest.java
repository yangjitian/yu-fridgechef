package com.yudi.backend.service;

import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.dto.meal.DirectCookRequest;
import com.yudi.backend.dto.meal.SaveFavoriteRecipeRequest;
import com.yudi.backend.entity.CookingRecord;
import com.yudi.backend.entity.FavoriteRecipe;
import com.yudi.backend.entity.FridgeSpace;
import com.yudi.backend.entity.IngredientDict;
import com.yudi.backend.entity.MealPlanDish;
import com.yudi.backend.exception.BusinessException;
import com.yudi.backend.mapper.CookingRecordMapper;
import com.yudi.backend.mapper.FavoriteRecipeMapper;
import com.yudi.backend.mapper.MealPlanDishMapper;
import com.yudi.backend.service.impl.FavoriteRecipeServiceImpl;
import com.yudi.backend.vo.inventory.FifoDeductedBatchVO;
import com.yudi.backend.vo.inventory.FifoDeductionResultVO;
import com.yudi.backend.vo.meal.DirectCookResultVO;
import com.yudi.backend.vo.meal.FavoriteRecipeVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FavoriteRecipeServiceImplTest {

    @Mock
    private FavoriteRecipeMapper favoriteRecipeMapper;

    @Mock
    private MealPlanDishMapper mealPlanDishMapper;

    @Mock
    private SpacePermissionService spacePermissionService;

    @Mock
    private InventoryService inventoryService;

    @Mock
    private IngredientDictService ingredientDictService;

    @Mock
    private CookingRecordMapper cookingRecordMapper;

    private FavoriteRecipeServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new FavoriteRecipeServiceImpl(
                favoriteRecipeMapper,
                mealPlanDishMapper,
                spacePermissionService,
                inventoryService,
                ingredientDictService,
                cookingRecordMapper,
                new AssetCatalogService()
        );
        when(spacePermissionService.requireMember(10L, 1L)).thenReturn(new FridgeSpace());
    }

    @Test
    void saveFavoriteFromDishAndRejectDuplicate() {
        MealPlanDish dish = new MealPlanDish();
        dish.setId(701L);
        dish.setMealPlanId(501L);
        dish.setSpaceId(10L);
        dish.setDishName("番茄炒蛋");
        dish.setCookMinutes(15);
        dish.setDifficulty("EASY");
        dish.setIngredientsJson("[]");
        dish.setStepsJson("[\"热锅炒制\"]");
        dish.setCalories(new BigDecimal("420"));
        dish.setProteinG(new BigDecimal("18"));
        dish.setFatG(new BigDecimal("22"));
        dish.setCarbsG(new BigDecimal("35"));

        when(mealPlanDishMapper.selectById(701L)).thenReturn(dish);
        when(favoriteRecipeMapper.selectCount(any())).thenReturn(0L);
        when(favoriteRecipeMapper.insert(any(FavoriteRecipe.class))).thenAnswer(inv -> {
            FavoriteRecipe r = inv.getArgument(0);
            r.setId(901L);
            return 1;
        });

        FavoriteRecipeVO vo = service.saveFavorite(10L, 1L, new SaveFavoriteRecipeRequest(
                701L, null, null, null, null, null, null, List.of("快手菜")));
        assertEquals(901L, vo.id());
        assertEquals("番茄炒蛋", vo.dishName());
        assertEquals(501L, vo.sourceMealPlanId());
        assertEquals("tomato-egg-chicken", vo.imageKey());
        assertEquals(0, vo.nutrition().calories().compareTo(new BigDecimal("420")));

        when(favoriteRecipeMapper.selectCount(any())).thenReturn(1L);
        BusinessException dupEx = assertThrows(BusinessException.class,
                () -> service.saveFavorite(10L, 1L, new SaveFavoriteRecipeRequest(
                        701L, null, null, null, null, null, null, null)));
        assertEquals(ErrorCode.OPERATION_FAILED.getCode(), dupEx.getCode());
    }

    @Test
    void cookFavoriteShouldScaleIngredientsDeductFifoAndSaveCookingRecord() {
        FavoriteRecipe recipe = new FavoriteRecipe();
        recipe.setId(905L);
        recipe.setSpaceId(10L);
        recipe.setDishName("红烧肉");
        recipe.setIngredientsJson(
                "[{\"name\":\"五花肉\",\"quantity\":250,\"unit\":\"g\",\"matchStatus\":\"SUFFICIENT\"},"
                        + "{\"name\":\"冰糖\",\"quantity\":15,\"unit\":\"g\",\"matchStatus\":\"MISSING\"}]");
        recipe.setNutritionJson("{\"calories\":480,\"proteinG\":18,\"fatG\":32,\"carbsG\":24}");
        when(favoriteRecipeMapper.selectById(905L)).thenReturn(recipe);

        IngredientDict porkDict = new IngredientDict();
        porkDict.setId(13L);
        when(ingredientDictService.matchByNameOrAlias(10L, "五花肉")).thenReturn(porkDict);
        when(ingredientDictService.matchByNameOrAlias(10L, "冰糖")).thenReturn(null);

        FifoDeductedBatchVO batch = new FifoDeductedBatchVO(
                31L, "五花肉", new BigDecimal("500"), BigDecimal.ZERO, "g", LocalDate.now().plusDays(3));
        when(inventoryService.deductByIngredientFifo(
                10L, 1L, "五花肉", 13L, new BigDecimal("500"), "FAVORITE_RECIPE", 905L))
                .thenReturn(new FifoDeductionResultVO(
                        "五花肉", new BigDecimal("500"), new BigDecimal("500"), BigDecimal.ZERO, List.of(batch)));
        when(inventoryService.deductByIngredientFifo(
                10L, 1L, "冰糖", null, new BigDecimal("30"), "FAVORITE_RECIPE", 905L))
                .thenReturn(new FifoDeductionResultVO(
                        "冰糖", new BigDecimal("30"), BigDecimal.ZERO, new BigDecimal("30"), List.of()));
        when(cookingRecordMapper.insert(any(CookingRecord.class))).thenAnswer(inv -> {
            CookingRecord rec = inv.getArgument(0);
            rec.setId(1201L);
            return 1;
        });

        DirectCookResultVO result = service.cookFavorite(10L, 905L, 1L, new DirectCookRequest(2, "少放糖"));
        assertEquals(1, result.deductedBatches().size());
        assertEquals(1, result.shortageItems().size());
        assertEquals("冰糖", result.shortageItems().get(0).ingredientName());
        assertEquals(0, result.shortageItems().get(0).quantity().compareTo(new BigDecimal("30")));
        assertEquals("braised-pork", result.imageKey());
        assertEquals("/assets/recipes/braised-pork.jpg", result.imageUrl());
        assertNull(result.cookingRecord().mealPlanId());
        assertEquals(0, result.cookingRecord().calories().compareTo(new BigDecimal("960")));
        assertEquals("braised-pork", result.cookingRecord().imageKey());

        ArgumentCaptor<CookingRecord> recCaptor = ArgumentCaptor.forClass(CookingRecord.class);
        verify(cookingRecordMapper).insert(recCaptor.capture());
        assertEquals(2, recCaptor.getValue().getServings());
        assertEquals("少放糖", recCaptor.getValue().getNotes());
    }
}
