package com.yudi.backend.service;

import com.yudi.backend.service.AssetCatalogService.AssetMatch;
import com.yudi.backend.vo.asset.AssetManifestVO;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class AssetCatalogServiceTest {

    private final AssetCatalogService service = new AssetCatalogService();

    @Test
    void shouldResolveAll27IngredientsAnd18RecipesExactly() {
        AssetManifestVO manifest = service.getManifest();
        assertEquals("/assets", manifest.baseUrl());
        assertEquals("/assets/login-hero.jpg", manifest.loginHeroUrl());
        assertEquals(27, manifest.ingredients().size());
        assertEquals(18, manifest.recipes().size());

        Map<String, String> expectedIngredients = Map.ofEntries(
                Map.entry("西红柿", "tomato"),
                Map.entry("纯牛奶", "milk"),
                Map.entry("鸡胸肉", "chicken-breast"),
                Map.entry("嫩豆腐", "tofu"),
                Map.entry("西兰花", "broccoli"),
                Map.entry("鸡蛋", "egg"),
                Map.entry("金针菇", "enoki"),
                Map.entry("基围虾", "shrimp"),
                Map.entry("大米", "rice"),
                Map.entry("食用油", "cooking-oil"),
                Map.entry("肥牛卷", "beef-roll"),
                Map.entry("速冻水饺", "dumpling"),
                Map.entry("娃娃菜", "baby-cabbage"),
                Map.entry("速冻手抓饼", "pancake"),
                Map.entry("挂面", "noodle"),
                Map.entry("辣椒酱", "chili-sauce"),
                Map.entry("青椒", "green-pepper"),
                Map.entry("大蒜", "garlic"),
                Map.entry("生抽", "soy-sauce"),
                Map.entry("酸萝卜", "pickled-radish"),
                Map.entry("土豆", "potato"),
                Map.entry("胡萝卜", "carrot"),
                Map.entry("黄瓜", "cucumber"),
                Map.entry("五花肉", "pork-belly"),
                Map.entry("排骨", "pork-ribs"),
                Map.entry("茄子", "eggplant"),
                Map.entry("香菇", "shiitake")
        );
        assertEquals(27, expectedIngredients.size());
        expectedIngredients.forEach((name, expectedKey) -> {
            AssetMatch match = service.resolveIngredient(name, null);
            assertEquals(expectedKey, match.imageKey(), "Failed ingredient: " + name);
            assertEquals("/assets/ingredients/" + expectedKey + ".jpg", match.imageUrl());
        });

        Map<String, String> expectedRecipes = Map.ofEntries(
                Map.entry("番茄鸡蛋鸡胸丁", "tomato-egg-chicken"),
                Map.entry("蒜蓉西兰花", "garlic-broccoli"),
                Map.entry("番茄肥牛锅", "tomato-beef-pot"),
                Map.entry("牛奶滑蛋虾仁", "milk-egg-shrimp"),
                Map.entry("金针菇青椒鸡丝", "enoki-chicken"),
                Map.entry("番茄鸡蛋面", "tomato-egg-noodle"),
                Map.entry("酥层手抓饼鸡蛋卷", "pancake-egg-roll"),
                Map.entry("牛奶嫩蛋羹", "milk-egg-custard"),
                Map.entry("花生拌鸡丝", "peanut-chicken"),
                Map.entry("番茄肥牛盖饭", "tomato-beef-rice"),
                Map.entry("红烧肉", "braised-pork"),
                Map.entry("糖醋排骨", "sweet-sour-ribs"),
                Map.entry("青椒土豆丝", "potato-shreds"),
                Map.entry("地三鲜", "di-san-xian"),
                Map.entry("番茄牛腩煲", "tomato-beef-brisket"),
                Map.entry("清蒸鲈鱼", "steamed-sea-bass"),
                Map.entry("紫菜蛋花汤", "seaweed-egg-drop-soup"),
                Map.entry("蛋炒饭", "egg-fried-rice")
        );
        assertEquals(18, expectedRecipes.size());
        expectedRecipes.forEach((dish, expectedKey) -> {
            AssetMatch match = service.resolveRecipe(dish);
            assertEquals(expectedKey, match.imageKey(), "Failed recipe: " + dish);
            assertEquals("/assets/recipes/" + expectedKey + ".jpg", match.imageUrl());
        });
    }

    @Test
    void shouldMatchInitSqlSynonymsPrefixesAndLongestContains() {
        assertEquals("milk", service.resolveIngredient("纯牛奶", List.of("全脂牛奶")).imageKey());
        assertEquals("tofu", service.resolveIngredient("北豆腐", List.of("老豆腐")).imageKey());
        assertEquals("shrimp", service.resolveIngredient("基围虾", null).imageKey());
        assertEquals("pancake", service.resolveIngredient("速冻手抓饼", null).imageKey());
        assertEquals("beef-roll", service.resolveIngredient("牛腩", List.of("牛肉")).imageKey());
        assertEquals("pork-belly", service.resolveIngredient("猪里脊", null).imageKey());
        assertEquals("pork-belly", service.resolveIngredient("新鲜带皮五花肉（500g）", null).imageKey());

        // 最长关键词包含匹配
        assertEquals("egg", service.resolveIngredient("农家土鸡蛋", null).imageKey());
        assertEquals("pork-ribs", service.resolveIngredient("精选猪排骨", null).imageKey());
        assertEquals("garlic-broccoli", service.resolveRecipe("蒜蓉清炒西兰花").imageKey());
        assertEquals("potato-shreds", service.resolveRecipe("酸辣土豆丝").imageKey());
        assertEquals("tomato-egg-chicken", service.resolveRecipe("家常番茄炒蛋").imageKey());
    }

    @Test
    void shouldReturnEmptyWhenUnmatchedAndSupportCustomBaseUrl() {
        AssetMatch ingMiss = service.resolveIngredient("冰镇气泡水", null);
        assertNull(ingMiss.imageKey());
        assertNull(ingMiss.imageUrl());

        AssetMatch recipeMiss = service.resolveRecipe("秘制未知私房菜");
        assertNull(recipeMiss.imageKey());
        assertNull(recipeMiss.imageUrl());

        AssetCatalogService cdnService = new AssetCatalogService("https://cdn.example.com/static/");
        assertEquals("https://cdn.example.com/static/login-hero.jpg", cdnService.getManifest().loginHeroUrl());
        assertEquals("https://cdn.example.com/static/ingredients/tomato.jpg",
                cdnService.resolveIngredient("西红柿", null).imageUrl());
        assertEquals("https://cdn.example.com/static/recipes/braised-pork.jpg",
                cdnService.resolveRecipe("红烧肉").imageUrl());
    }
}
