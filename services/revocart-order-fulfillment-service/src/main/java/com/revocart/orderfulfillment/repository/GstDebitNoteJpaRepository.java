package com.revocart.orderfulfillment.repository;

import com.revocart.orderfulfillment.entity.GstDebitNote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface GstDebitNoteJpaRepository extends JpaRepository<GstDebitNote, UUID> {
}
