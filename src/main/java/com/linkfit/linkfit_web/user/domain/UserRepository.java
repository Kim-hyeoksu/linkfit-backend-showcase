package com.linkfit.linkfit_web.user.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findBySocialIdAndSocialProvider(String socialId, SocialProvider socialProvider);

    Optional<User> findByIdAndDeletedAtIsNull(Long id);

    Optional<User> findBySocialIdAndSocialProviderAndDeletedAtIsNull(String socialId, SocialProvider socialProvider);

    List<User> findByDeletedAtIsNotNullAndDeletedAtBefore(LocalDateTime threshold);

    List<User> findByUserTypeAndPushEnabledIsTrueAndMorningBriefingEnabledIsTrueAndDeletedAtIsNull(UserType userType);
}
