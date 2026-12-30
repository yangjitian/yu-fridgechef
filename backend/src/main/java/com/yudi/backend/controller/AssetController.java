package com.yudi.backend.controller;

import com.yudi.backend.common.BaseResponse;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.common.PublicEndpoint;
import com.yudi.backend.exception.ThrowUtils;
import com.yudi.backend.service.AssetCatalogService;
import com.yudi.backend.vo.asset.AssetManifestVO;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;

/**
 * 静态配图资产清单与实时解析接口。
 */
@RestController
@RequestMapping("/api/v1/assets")
@RequiredArgsConstructor
public class AssetController {

    private final AssetCatalogService assetCatalogService;

    @PublicEndpoint
    @GetMapping("/manifest")
    public BaseResponse<AssetManifestVO> getManifest() {
        return BaseResponse.success(assetCatalogService.getManifest());
    }

    @PublicEndpoint
    @GetMapping("/resolve")
    public BaseResponse<AssetCatalogService.AssetMatch> resolve(
            @RequestParam String kind,
            @RequestParam String name) {
        ThrowUtils.throwIf(!StringUtils.hasText(kind), ErrorCode.PARAMETER_NULL, "资产类别 kind 不能为空");
        String normalizedKind = kind.trim().toLowerCase(Locale.ROOT);
        boolean isIngredient = "ingredient".equals(normalizedKind);
        boolean isRecipe = "recipe".equals(normalizedKind);
        ThrowUtils.throwIf(!isIngredient && !isRecipe,
                ErrorCode.PARAMETER_INVALID, "资产类别 kind 仅支持 ingredient 或 recipe");
        return BaseResponse.success(isIngredient
                ? assetCatalogService.resolveIngredient(name, null)
                : assetCatalogService.resolveRecipe(name));
    }
}
