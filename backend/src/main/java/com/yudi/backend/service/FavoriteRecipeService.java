package com.yudi.backend.service;

import com.yudi.backend.common.PageResult;
import com.yudi.backend.dto.meal.DirectCookRequest;
import com.yudi.backend.dto.meal.SaveFavoriteRecipeRequest;
import com.yudi.backend.vo.meal.DirectCookResultVO;
import com.yudi.backend.vo.meal.FavoriteRecipeVO;

/**
 * 空间收藏菜谱服务。
 */
public interface FavoriteRecipeService {

    FavoriteRecipeVO saveFavorite(Long spaceId, Long userId, SaveFavoriteRecipeRequest request);

    PageResult<FavoriteRecipeVO> pageFavorites(Long spaceId, Long userId, String keyword, long current, long size);

    void deleteFavorite(Long spaceId, Long id, Long userId);

    DirectCookResultVO cookFavorite(Long spaceId, Long id, Long userId, DirectCookRequest request);
}
