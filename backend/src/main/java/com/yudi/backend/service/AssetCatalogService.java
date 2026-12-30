package com.yudi.backend.service;

import com.yudi.backend.config.AppProperties;
import com.yudi.backend.vo.asset.AssetManifestVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 统一自动配图与静态资产清单解析服务（纯内存确定性映射，零外部存储依赖）。
 */
@Service
public class AssetCatalogService {

    private static final Pattern PARENS_PATTERN = Pattern.compile("\\([^)]*\\)|（[^）]*）");
    private static final Pattern WHITESPACE_PATTERN = Pattern.compile("\\s+");
    private static final List<String> MODIFIER_PREFIXES = List.of(
            "新鲜", "有机", "精选", "冷冻", "速冻", "冰鲜", "带皮", "去骨", "散装", "农家", "鲜", "嫩", "老", "纯", "大", "小"
    );

    private static final List<CatalogDefinition> INGREDIENT_DEFINITIONS = List.of(
            def("tomato", "/ingredients/tomato.jpg", "西红柿", "番茄", "圣女果", "小番茄", "千禧果", "tomato"),
            def("milk", "/ingredients/milk.jpg", "纯牛奶", "鲜牛奶", "全脂牛奶", "脱脂牛奶", "低脂牛奶", "牛奶", "鲜奶", "milk"),
            def("chicken-breast", "/ingredients/chicken-breast.jpg", "鸡胸肉", "鸡脯肉", "鸡胸", "鸡丝", "鸡丁", "chicken-breast", "chicken breast"),
            def("tofu", "/ingredients/tofu.jpg", "豆腐", "嫩豆腐", "内酯豆腐", "水豆腐", "北豆腐", "老豆腐", "卤水豆腐", "tofu"),
            def("broccoli", "/ingredients/broccoli.jpg", "西兰花", "绿菜花", "青花菜", "花椰菜", "broccoli"),
            def("egg", "/ingredients/egg.jpg", "鸡蛋", "土鸡蛋", "鲜鸡蛋", "柴鸡蛋", "笨鸡蛋", "egg"),
            def("enoki", "/ingredients/enoki.jpg", "金针菇", "金菇", "毛菇", "enoki"),
            def("shrimp", "/ingredients/shrimp.jpg", "基围虾", "鲜虾", "大虾", "白虾", "虾仁", "青虾", "海虾", "对虾", "明虾", "shrimp"),
            def("rice", "/ingredients/rice.jpg", "大米", "东北大米", "丝苗米", "长粒香", "五常大米", "泰国香米", "珍珠米", "粳米", "米饭", "rice"),
            def("cooking-oil", "/ingredients/cooking-oil.jpg", "食用油", "花生油", "玉米油", "菜籽油", "大豆油", "葵花籽油", "调和油", "橄榄油", "植物油", "cooking-oil"),
            def("beef-roll", "/ingredients/beef-roll.jpg", "肥牛卷", "肥牛片", "火锅肥牛", "肥牛", "牛腩", "牛肉", "牛肉卷", "雪花牛肉", "beef-roll", "beef"),
            def("dumpling", "/ingredients/dumpling.jpg", "速冻水饺", "冷冻饺子", "玉米猪肉水饺", "水饺", "饺子", "云吞", "馄饨", "dumpling"),
            def("baby-cabbage", "/ingredients/baby-cabbage.jpg", "娃娃菜", "小白菜", "黄心白菜", "大白菜", "白菜", "baby-cabbage"),
            def("pancake", "/ingredients/pancake.jpg", "速冻手抓饼", "手抓饼胚", "葱油手抓饼", "手抓饼", "葱油饼", "pancake"),
            def("noodle", "/ingredients/noodle.jpg", "挂面", "龙须面", "干面条", "面条", "阳春面", "拉面", "鸡蛋面", "手擀面", "noodle"),
            def("chili-sauce", "/ingredients/chili-sauce.jpg", "辣椒酱", "蒜蓉辣酱", "油泼辣子", "豆瓣辣酱", "辣酱", "老干妈", "剁椒酱", "甜辣酱", "chili-sauce"),
            def("green-pepper", "/ingredients/green-pepper.jpg", "青椒", "菜椒", "甜椒", "柿子椒", "尖椒", "螺丝椒", "青辣椒", "green-pepper"),
            def("garlic", "/ingredients/garlic.jpg", "大蒜", "蒜头", "蒜瓣", "紫皮蒜", "独头蒜", "蒜米", "蒜蓉", "garlic"),
            def("soy-sauce", "/ingredients/soy-sauce.jpg", "生抽", "酱油", "味极鲜", "老抽", "蒸鱼豉油", "海鲜酱油", "soy-sauce"),
            def("pickled-radish", "/ingredients/pickled-radish.jpg", "酸萝卜", "泡萝卜", "腌萝卜", "萝卜条", "泡椒萝卜", "老坛酸萝卜", "pickled-radish"),
            def("potato", "/ingredients/potato.jpg", "土豆", "马铃薯", "洋芋", "山药蛋", "小土豆", "黄心土豆", "potato"),
            def("carrot", "/ingredients/carrot.jpg", "胡萝卜", "红萝卜", "甘荀", "水果胡萝卜", "carrot"),
            def("cucumber", "/ingredients/cucumber.jpg", "黄瓜", "青瓜", "刺黄瓜", "水果黄瓜", "旱黄瓜", "cucumber"),
            def("pork-belly", "/ingredients/pork-belly.jpg", "五花肉", "猪五花", "带皮五花肉", "猪里脊", "猪瘦肉", "里脊肉", "猪肉", "梅花肉", "pork-belly"),
            def("pork-ribs", "/ingredients/pork-ribs.jpg", "排骨", "猪排骨", "肋排", "小排", "仔排", "pork-ribs"),
            def("eggplant", "/ingredients/eggplant.jpg", "茄子", "紫茄子", "长茄子", "圆茄子", "线茄", "eggplant"),
            def("shiitake", "/ingredients/shiitake.jpg", "香菇", "冬菇", "花菇", "鲜香菇", "干香菇", "shiitake")
    );

    private static final List<CatalogDefinition> RECIPE_DEFINITIONS = List.of(
            def("tomato-egg-chicken", "/recipes/tomato-egg-chicken.jpg", "番茄鸡蛋鸡胸丁", "番茄滑蛋鸡丁", "番茄滑蛋鸡胸肉", "番茄鸡丁", "番茄炒蛋", "番茄炒鸡蛋", "西红柿炒鸡蛋", "西红柿炒蛋", "番茄滑蛋", "tomato-egg-chicken"),
            def("garlic-broccoli", "/recipes/garlic-broccoli.jpg", "蒜蓉西兰花", "蒜蓉清炒西兰花", "清炒西兰花", "白灼西兰花", "蚝油西兰花", "garlic-broccoli"),
            def("tomato-beef-pot", "/recipes/tomato-beef-pot.jpg", "番茄肥牛锅", "番茄肥牛金针菇锅", "番茄肥牛小火锅", "酸汤肥牛", "番茄肥牛汤锅", "番茄肥牛", "tomato-beef-pot"),
            def("milk-egg-shrimp", "/recipes/milk-egg-shrimp.jpg", "牛奶滑蛋虾仁", "鲜奶滑蛋虾仁", "滑蛋虾仁", "虾仁滑蛋", "milk-egg-shrimp"),
            def("enoki-chicken", "/recipes/enoki-chicken.jpg", "金针菇青椒鸡丝", "金针菇炒鸡丝", "青椒鸡丝炒金针菇", "鸡丝炒金针菇", "金针菇鸡丝", "青椒炒鸡丝", "enoki-chicken"),
            def("tomato-egg-noodle", "/recipes/tomato-egg-noodle.jpg", "番茄鸡蛋面", "番茄鸡蛋汤面", "西红柿鸡蛋面", "番茄滑蛋面", "tomato-egg-noodle"),
            def("pancake-egg-roll", "/recipes/pancake-egg-roll.jpg", "酥层手抓饼鸡蛋卷", "手抓饼鸡蛋卷", "香酥鸡蛋手抓饼", "手抓饼夹蛋", "鸡蛋灌饼", "手抓饼", "pancake-egg-roll"),
            def("milk-egg-custard", "/recipes/milk-egg-custard.jpg", "牛奶嫩蛋羹", "牛奶蒸蛋羹", "鲜奶炖蛋", "牛奶蒸蛋", "嫩滑鸡蛋羹", "鸡蛋羹", "milk-egg-custard"),
            def("peanut-chicken", "/recipes/peanut-chicken.jpg", "花生拌鸡丝", "椒麻花生鸡丝", "凉拌鸡丝", "手撕鸡丝", "口水鸡丝", "peanut-chicken"),
            def("tomato-beef-rice", "/recipes/tomato-beef-rice.jpg", "番茄肥牛盖饭", "番茄肥牛烩饭", "番茄肥牛饭", "肥牛盖饭", "番茄牛肉饭", "tomato-beef-rice"),
            def("braised-pork", "/recipes/braised-pork.jpg", "红烧肉", "毛氏红烧肉", "秘制红烧肉", "外婆红烧肉", "braised-pork"),
            def("sweet-sour-ribs", "/recipes/sweet-sour-ribs.jpg", "糖醋排骨", "糖醋小排", "话梅糖醋排骨", "红烧排骨", "sweet-sour-ribs"),
            def("potato-shreds", "/recipes/potato-shreds.jpg", "青椒土豆丝", "酸辣土豆丝", "醋溜土豆丝", "清炒土豆丝", "家常土豆丝", "potato-shreds"),
            def("di-san-xian", "/recipes/di-san-xian.jpg", "地三鲜", "东北地三鲜", "少油地三鲜", "烧茄子土豆青椒", "di-san-xian"),
            def("tomato-beef-brisket", "/recipes/tomato-beef-brisket.jpg", "番茄牛腩", "番茄牛腩煲", "西红柿炖牛腩", "番茄炖牛腩", "茄汁牛腩", "tomato-beef-brisket"),
            def("steamed-sea-bass", "/recipes/steamed-sea-bass.jpg", "清蒸鲈鱼", "葱油清蒸鲈鱼", "清蒸鱼", "豉油蒸鱼", "steamed-sea-bass"),
            def("seaweed-egg-drop-soup", "/recipes/seaweed-egg-drop-soup.jpg", "紫菜蛋花汤", "紫菜鸡蛋汤", "番茄紫菜蛋花汤", "seaweed-egg-drop-soup"),
            def("egg-fried-rice", "/recipes/egg-fried-rice.jpg", "蛋炒饭", "双蛋炒饭", "黄金蛋炒饭", "扬州炒饭", "葱花蛋炒饭", "egg-fried-rice")
    );

    public static final AssetCatalogService DEFAULT = new AssetCatalogService();

    private final String baseUrl;
    private final CatalogIndex ingredientIndex;
    private final CatalogIndex recipeIndex;

    public static AssetCatalogService orDefault(AssetCatalogService instance) {
        return instance != null ? instance : DEFAULT;
    }

    public AssetCatalogService() {
        this(new AppProperties());
    }

    public AssetCatalogService(String customBaseUrl) {
        this(createProperties(customBaseUrl));
    }

    @Autowired
    public AssetCatalogService(AppProperties appProperties) {
        AppProperties effective = appProperties == null ? new AppProperties() : appProperties;
        AppProperties.Assets assets = effective.getAssets() == null
                ? new AppProperties.Assets()
                : effective.getAssets();
        this.baseUrl = assets.normalizedBaseUrl();
        this.ingredientIndex = buildIndex(INGREDIENT_DEFINITIONS);
        this.recipeIndex = buildIndex(RECIPE_DEFINITIONS);
    }

    /**
     * 解析标准食材或库存食材的静态配图，支持 4 级确定性匹配；未命中返回空字段对象。
     */
    public AssetMatch resolveIngredient(String standardName, Collection<String> aliases) {
        List<String> candidates = new ArrayList<>();
        if (StringUtils.hasText(standardName)) {
            candidates.add(standardName);
        }
        if (aliases != null) {
            for (String alias : aliases) {
                if (StringUtils.hasText(alias)) {
                    candidates.add(alias);
                }
            }
        }
        return resolveFromIndex(ingredientIndex, candidates);
    }

    /**
     * 解析菜谱成品静态配图，支持 4 级确定性匹配；未命中返回空字段对象。
     */
    public AssetMatch resolveRecipe(String dishName) {
        if (!StringUtils.hasText(dishName)) {
            return AssetMatch.empty();
        }
        return resolveFromIndex(recipeIndex, List.of(dishName));
    }

    /**
     * 返回完整静态资产清单，供前端启动时缓存一次实现即时本地自动配图。
     */
    public AssetManifestVO getManifest() {
        return new AssetManifestVO(
                baseUrl.isEmpty() ? "/" : baseUrl,
                buildUrl("/login-hero.jpg"),
                toManifestEntries(ingredientIndex.entries()),
                toManifestEntries(recipeIndex.entries())
        );
    }

    private List<AssetManifestVO.AssetEntryVO> toManifestEntries(List<CatalogEntry> entries) {
        return entries.stream()
                .map(entry -> new AssetManifestVO.AssetEntryVO(entry.key(), entry.url(), entry.keywords()))
                .toList();
    }

    private CatalogIndex buildIndex(List<CatalogDefinition> definitions) {
        List<CatalogEntry> entries = new ArrayList<>(definitions.size());
        Map<String, CatalogEntry> exactMap = new LinkedHashMap<>();
        List<KeywordMapping> keywordMappings = new ArrayList<>();
        for (CatalogDefinition def : definitions) {
            CatalogEntry entry = new CatalogEntry(def.key(), buildUrl(def.relativePath()), def.keywords());
            entries.add(entry);
            for (String kw : def.keywords()) {
                String normalized = cleanToken(kw);
                if (StringUtils.hasText(normalized)) {
                    exactMap.putIfAbsent(normalized, entry);
                    keywordMappings.add(new KeywordMapping(normalized, entry));
                }
            }
        }
        return new CatalogIndex(List.copyOf(entries), Map.copyOf(exactMap), List.copyOf(keywordMappings));
    }

    private AssetMatch resolveFromIndex(CatalogIndex index, List<String> rawCandidates) {
        if (rawCandidates == null || rawCandidates.isEmpty()) {
            return AssetMatch.empty();
        }
        List<String> cleanedList = new ArrayList<>(rawCandidates.size());
        List<String> strippedList = new ArrayList<>(rawCandidates.size());
        for (String raw : rawCandidates) {
            String cleaned = cleanToken(raw);
            if (!StringUtils.hasText(cleaned)) {
                continue;
            }
            cleanedList.add(cleaned);
            String stripped = stripModifierPrefixes(cleaned);
            if (StringUtils.hasText(stripped) && !stripped.equals(cleaned)) {
                strippedList.add(stripped);
            }
        }
        if (cleanedList.isEmpty()) {
            return AssetMatch.empty();
        }

        // 第 2 级：精确命中（先查原词，再去修饰前缀后查）
        for (String candidate : cleanedList) {
            CatalogEntry hit = index.exactMap().get(candidate);
            if (hit != null) {
                return new AssetMatch(hit.key(), hit.url());
            }
        }
        for (String candidate : strippedList) {
            CatalogEntry hit = index.exactMap().get(candidate);
            if (hit != null) {
                return new AssetMatch(hit.key(), hit.url());
            }
        }

        // 第 3 级：最长关键词包含匹配
        CatalogEntry bestEntry = null;
        int bestLen = 0;
        List<String> searchSpace = new ArrayList<>(cleanedList.size() + strippedList.size());
        searchSpace.addAll(cleanedList);
        searchSpace.addAll(strippedList);

        for (String candidate : searchSpace) {
            for (KeywordMapping mapping : index.keywordMappings()) {
                String kw = mapping.normalizedKeyword();
                if (kw.length() > bestLen && candidate.contains(kw)) {
                    bestLen = kw.length();
                    bestEntry = mapping.entry();
                }
            }
        }
        if (bestEntry != null) {
            return new AssetMatch(bestEntry.key(), bestEntry.url());
        }

        // 第 4 级：未命中回退空字段
        return AssetMatch.empty();
    }

    private String cleanToken(String raw) {
        if (!StringUtils.hasText(raw)) {
            return "";
        }
        String withoutParens = PARENS_PATTERN.matcher(raw).replaceAll("");
        String collapsed = WHITESPACE_PATTERN.matcher(withoutParens).replaceAll("");
        return collapsed.trim().toLowerCase(Locale.ROOT);
    }

    private String stripModifierPrefixes(String cleaned) {
        String current = cleaned;
        boolean changed = true;
        while (changed && current.length() > 2) {
            changed = false;
            for (String prefix : MODIFIER_PREFIXES) {
                if (current.startsWith(prefix) && current.length() - prefix.length() >= 2) {
                    current = current.substring(prefix.length());
                    changed = true;
                    break;
                }
            }
        }
        return current;
    }

    private String buildUrl(String relativePath) {
        return baseUrl + relativePath;
    }

    private static AppProperties createProperties(String customBaseUrl) {
        AppProperties properties = new AppProperties();
        properties.getAssets().setBaseUrl(customBaseUrl);
        return properties;
    }

    private static CatalogDefinition def(String key, String relativePath, String... keywords) {
        return new CatalogDefinition(key, relativePath, List.of(keywords));
    }

    private record CatalogDefinition(String key, String relativePath, List<String> keywords) {
    }

    private record CatalogEntry(String key, String url, List<String> keywords) {
    }

    private record KeywordMapping(String normalizedKeyword, CatalogEntry entry) {
    }

    private record CatalogIndex(
            List<CatalogEntry> entries,
            Map<String, CatalogEntry> exactMap,
            List<KeywordMapping> keywordMappings
    ) {
    }

    /**
     * 单条资产匹配结果，未命中时两字段均为 null。
     */
    public record AssetMatch(String imageKey, String imageUrl) {
        public static AssetMatch empty() {
            return new AssetMatch(null, null);
        }
    }
}
