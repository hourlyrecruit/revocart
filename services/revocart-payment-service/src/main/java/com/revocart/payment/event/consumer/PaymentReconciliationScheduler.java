package com.revocart.payment.event.consumer;
import com.revocart.payment.domain.PaymentStatus; import com.revocart.payment.domain.RefundStatus; import com.revocart.payment.repository.PaymentTransactionRepository; import com.revocart.payment.repository.PaymentRefundRepository; import com.revocart.payment.service.PaymentApplicationService; import org.slf4j.Logger; import org.slf4j.LoggerFactory; import org.springframework.scheduling.annotation.Scheduled; import org.springframework.stereotype.Component;
@Component
public class PaymentReconciliationScheduler {
 private static final Logger log=LoggerFactory.getLogger(PaymentReconciliationScheduler.class);
 private final PaymentTransactionRepository payments; private final PaymentRefundRepository refunds; private final PaymentApplicationService service;
 public PaymentReconciliationScheduler(PaymentTransactionRepository payments,PaymentRefundRepository refunds,PaymentApplicationService service){this.payments=payments;this.refunds=refunds;this.service=service;}
 @Scheduled(fixedDelayString="${revocart.payment.reconciliation-poll-ms:60000}")
 public void reconcileUncertainTransactions(){payments.findTop50ByStatusOrderByCreatedAtAsc(PaymentStatus.RECONCILIATION_REQUIRED).forEach(p->tryReconcile(p.getId()));payments.findTop50ByStatusInAndCreatedAtBeforeOrderByCreatedAtAsc(java.util.List.of(PaymentStatus.CREATED,PaymentStatus.AUTHORIZED),java.time.Instant.now().minusSeconds(120)).forEach(p->tryReconcile(p.getId()));refunds.findTop50ByStatusOrderByCreatedAtAsc(RefundStatus.RECONCILIATION_REQUIRED).forEach(r->tryReconcile(r.getPayment().getId()));refunds.findTop50ByStatusOrderByCreatedAtAsc(RefundStatus.PROCESSING).forEach(r->tryReconcile(r.getPayment().getId()));}
 private void tryReconcile(java.util.UUID id){try{service.reconcile(id);}catch(Exception ex){log.warn("Scheduled payment reconciliation remains pending for {}",id);}}
}
