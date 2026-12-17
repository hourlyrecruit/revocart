package com.revocart.orderfulfillment.repository;

import com.revocart.orderfulfillment.entity.GstCreditNote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface GstCreditNoteJpaRepository extends JpaRepository<GstCreditNote, UUID> {
}
