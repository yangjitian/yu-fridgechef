package com.yudi.backend.service;

import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.dto.ingredient.SaveIngredientRequest;
import com.yudi.backend.entity.FridgeSpace;
import com.yudi.backend.entity.IngredientDict;
import com.yudi.backend.exception.BusinessException;
import com.yudi.backend.mapper.IngredientDictMapper;
import com.yudi.backend.mapper.InventoryItemMapper;
import com.yudi.backend.service.impl.IngredientDictServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IngredientDictServiceImplTest {

    @Mock
    private IngredientDictMapper ingredientDictMapper;

    @Mock
    private InventoryItemMapper inventoryItemMapper;

    @Mock
    private SpacePermissionService spacePermissionService;

    private IngredientDictServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new IngredientDictServiceImpl(ingredientDictMapper, inventoryItemMapper, spacePermissionService);
    }

    @Test
    void createGlobalShouldRejectDuplicateAndDeleteShouldRejectWhenReferenced() {
        when(ingredientDictMapper.selectCount(any())).thenReturn(1L);
        SaveIngredientRequest req = new SaveIngredientRequest(
                "西红柿", List.of("番茄"), "VEGETABLE", "FRIDGE",
                7, "个", new BigDecimal("150"), new BigDecimal("18"),
                BigDecimal.ONE, BigDecimal.ZERO, new BigDecimal("3.9")
        );

        BusinessException dupEx = assertThrows(BusinessException.class,
                () -> service.createGlobalIngredient(req));
        assertEquals(ErrorCode.INGREDIENT_ALREADY_EXISTS.getCode(), dupEx.getCode());

        IngredientDict globalDict = dict(1L, null, "西红柿", List.of("番茄"));
        when(ingredientDictMapper.selectById(1L)).thenReturn(globalDict);
        when(inventoryItemMapper.selectCount(any())).thenReturn(2L);

        BusinessException inUseEx = assertThrows(BusinessException.class,
                () -> service.deleteGlobalIngredient(1L));
        assertEquals(ErrorCode.INGREDIENT_IN_USE.getCode(), inUseEx.getCode());
    }

    @Test
    void spaceMemberCannotModifyGlobalIngredient() {
        when(spacePermissionService.requireMember(10L, 2L)).thenReturn(new FridgeSpace());
        when(ingredientDictMapper.selectById(1L)).thenReturn(dict(1L, null, "西红柿", List.of("番茄")));

        SaveIngredientRequest req = new SaveIngredientRequest(
                "改名", List.of(), "VEGETABLE", "FRIDGE", 5, "个",
                null, null, null, null, null
        );
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.updateSpaceIngredient(10L, 1L, 2L, req));
        assertEquals(ErrorCode.NO_PERMISSION.getCode(), ex.getCode());
    }

    @Test
    void matchByNameOrAliasShouldPreferSpacePrivateAndExactTier() {
        IngredientDict globalTomato = dict(1L, null, "西红柿", List.of("番茄", "圣女果"));
        IngredientDict spaceTomato = dict(2L, 10L, "西红柿", List.of("小番茄"));
        IngredientDict globalMilk = dict(3L, null, "纯牛奶", List.of("鲜牛奶", "全脂牛奶"));

        when(ingredientDictMapper.selectList(any())).thenReturn(List.of(globalTomato, spaceTomato, globalMilk));

        IngredientDict exactMatched = service.matchByNameOrAlias(10L, "西红柿");
        assertNotNull(exactMatched);
        assertEquals(2L, exactMatched.getId());

        IngredientDict aliasMatched = service.matchByNameOrAlias(10L, "鲜牛奶");
        assertNotNull(aliasMatched);
        assertEquals(3L, aliasMatched.getId());

        IngredientDict containsMatched = service.matchByNameOrAlias(10L, "有机鲜牛奶");
        assertNotNull(containsMatched);
        assertEquals(3L, containsMatched.getId());

        assertNull(service.matchByNameOrAlias(10L, "完全不存在的食材"));
    }

    private static IngredientDict dict(Long id, Long spaceId, String name, List<String> aliases) {
        IngredientDict d = new IngredientDict();
        d.setId(id);
        d.setSpaceId(spaceId);
        d.setStandardName(name);
        d.setAliases(aliases);
        d.setCategory("VEGETABLE");
        d.setDefaultZone("FRIDGE");
        d.setDefaultShelfLifeDays(7);
        d.setDefaultUnit("个");
        d.setEnabled(true);
        return d;
    }
}
