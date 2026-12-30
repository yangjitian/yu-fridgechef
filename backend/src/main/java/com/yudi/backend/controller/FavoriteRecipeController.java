package com.yudi.backend.controller;

import com.yudi.backend.common.BaseResponse;
import com.yudi.backend.common.PageResult;
import com.yudi.backend.common.UserContext;
import com.yudi.backend.dto.meal.DirectCookRequest;
import com.yudi.backend.dto.meal.SaveFavoriteRecipeRequest;
import com.yudi.backend.service.FavoriteRecipeService;
import com.yudi.backend.vo.meal.DirectCookResultVO;
import com.yudi.backend.vo.meal.FavoriteRecipeVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 空间收藏菜谱接口控制器。
 */
@RestController
@RequestMapping("/api/v1/spaces/{spaceId}/favorite-recipes")
@RequiredArgsConstructor
public class FavoriteRecipeController {

    private final FavoriteRecipeService favoriteRecipeService;

    @PostMapping
    public BaseResponse<FavoriteRecipeVO> saveFavorite(
            @PathVariable Long spaceId,
            @Valid @RequestBody SaveFavoriteRecipeRequest request) {
        return BaseResponse.success(favoriteRecipeService.saveFavorite(spaceId, UserContext.getUserId(), request));
    }

    @GetMapping
    public BaseResponse<PageResult<FavoriteRecipeVO>> pageFavorites(
            @PathVariable Long spaceId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long current,
            @RequestParam(defaultValue = "20") long size) {
        return BaseResponse.success(
                favoriteRecipeService.pageFavorites(spaceId, UserContext.getUserId(), keyword, current, size));
    }

    @DeleteMapping("/{id}")
    public BaseResponse<Void> deleteFavorite(
            @PathVariable Long spaceId,
            @PathVariable Long id) {
        favoriteRecipeService.deleteFavorite(spaceId, id, UserContext.getUserId());
        return BaseResponse.success();
    }

    @PostMapping("/{id}/cook")
    public BaseResponse<DirectCookResultVO> cookFavorite(
            @PathVariable Long spaceId,
            @PathVariable Long id,
            @Valid @RequestBody(required = false) DirectCookRequest request) {
        return BaseResponse.success(
                favoriteRecipeService.cookFavorite(spaceId, id, UserContext.getUserId(), request));
    }
}
