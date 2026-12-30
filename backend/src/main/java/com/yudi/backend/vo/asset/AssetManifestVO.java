package com.yudi.backend.vo.asset;

import java.util.List;

/**
 * 前端启动预加载的静态配图资产清单视图。
 */
public record AssetManifestVO(
        String baseUrl,
        String loginHeroUrl,
        List<AssetEntryVO> ingredients,
        List<AssetEntryVO> recipes
) {

    public record AssetEntryVO(
            String key,
            String url,
            List<String> keywords
    ) {
    }
}
