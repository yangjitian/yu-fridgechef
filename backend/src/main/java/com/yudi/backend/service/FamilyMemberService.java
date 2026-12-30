package com.yudi.backend.service;

import com.yudi.backend.dto.space.SaveFamilyMemberRequest;
import com.yudi.backend.vo.dietary.MergedDietaryConstraintsVO;
import com.yudi.backend.vo.space.FamilyMemberProfileVO;

import java.util.List;

/**
 * 无账号家庭共同用餐成员档案服务。
 */
public interface FamilyMemberService {

    List<FamilyMemberProfileVO> listProfiles(Long spaceId, Long userId);

    FamilyMemberProfileVO ensureMeProfile(Long spaceId, Long userId);

    FamilyMemberProfileVO createProfile(Long spaceId, Long userId, SaveFamilyMemberRequest request);

    FamilyMemberProfileVO updateProfile(Long spaceId, Long memberId, Long userId, SaveFamilyMemberRequest request);

    void deleteProfile(Long spaceId, Long memberId, Long userId);

    MergedDietaryConstraintsVO mergeConstraintsByProfileIds(Long spaceId, List<Long> memberProfileIds);
}
