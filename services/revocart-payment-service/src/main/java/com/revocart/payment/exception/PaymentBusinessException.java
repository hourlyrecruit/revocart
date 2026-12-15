package com.revocart.payment.exception;
import org.springframework.http.HttpStatus;
public class PaymentBusinessException extends RuntimeException {
 private final HttpStatus status; private final String code;
 public PaymentBusinessException(HttpStatus status,String code,String message){super(message);this.status=status;this.code=code;}
 public HttpStatus getStatus(){return status;} public String getCode(){return code;}
 public static PaymentBusinessException notFound(String message){return new PaymentBusinessException(HttpStatus.NOT_FOUND,"PAYMENT_NOT_FOUND",message);}
 public static PaymentBusinessException conflict(String message){return new PaymentBusinessException(HttpStatus.CONFLICT,"PAYMENT_CONFLICT",message);}
}
