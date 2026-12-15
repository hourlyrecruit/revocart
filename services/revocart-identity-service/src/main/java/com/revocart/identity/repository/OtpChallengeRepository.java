package com.revocart.identity.repository;

import com.revocart.identity.entity.OtpChallenge;
import com.revocart.identity.entity.OtpPurpose;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OtpChallengeRepository extends JpaRepository<OtpChallenge, UUID> {

    Optional<OtpChallenge> findTopByTargetIgnoreCaseAndPurposeAndVerifiedFalseOrderByCreatedAtDesc(
            String target,
            OtpPurpose purpose
    );
}
