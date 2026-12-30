package com.yudi.backend.service;

import com.yudi.backend.dto.dietary.UpdateDietaryProfileRequest;
import com.yudi.backend.vo.dietary.DietaryProfileVO;
import com.yudi.backend.vo.dietary.MergedDietaryConstraintsVO;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 个人饮食偏好与忌口画像服务。
 */
public interface DietaryProfileService {

    /**
     * 查询个人饮食画像（缺失时自动补建默认画像）。
     */
    DietaryProfileVO getOrCreateProfile(Long userId);

    /**
     * 初始化默认饮食画像（用于新用户注册事务内调用）。
     */
    void initDefaultProfile(Long userId);

    /**
     * 更新个人饮食偏好与忌口画像。
     */
    DietaryProfileVO updateProfile(Long userId, UpdateDietaryProfileRequest request);

    /**
     * 批量查询指定用户列表的饮食画像摘要。
     */
    Map<Long, DietaryProfileVO> getProfilesByUserIds(Collection<Long> userIds);

    /**
     * 合并多位用餐成员的硬约束（过敏原/忌口/饮食限制取严格并集）与软偏好。
     */
    MergedDietaryConstraintsVO mergeConstraintsForUsers(List<Long> userIds);
}
