package com.revocart.payment.gateway;
import java.math.BigDecimal; import java.util.*; import org.springframework.stereotype.Component; import org.springframework.web.client.RestClient;
@Component
public class RazorpayGateway {
 private final RestClient client; private final RazorpayProperties properties;
 public RazorpayGateway(RestClient razorpayRestClient,RazorpayProperties properties){this.client=razorpayRestClient;this.properties=properties;}
 public Map<String,Object> createOrder(UUID paymentId,BigDecimal amount,String currency){
  Map<String,Object> captureOptions=Map.of("automatic_expiry_period",properties.getAutomaticExpiryPeriod(),"manual_expiry_period",properties.getManualExpiryPeriod(),"refund_speed","normal");
  Map<String,Object> payment=Map.of("capture","automatic","capture_options",captureOptions);
  Map<String,Object> body=new HashMap<>(); body.put("amount",toMinor(amount)); body.put("currency",currency); body.put("receipt",receipt(paymentId)); body.put("payment",payment); body.put("notes",Map.of("revocartPaymentId",paymentId.toString()));
  return client.post().uri("/orders").body(body).retrieve().body(Map.class);
 }
 public Map<String,Object> fetchPayment(String paymentRef){return client.get().uri("/payments/{id}",paymentRef).retrieve().body(Map.class);}
 public Map<String,Object> createRefund(String paymentRef,UUID refundId,BigDecimal amount,String reason){
  Map<String,Object> body=new HashMap<>(); body.put("amount",toMinor(amount)); body.put("notes",Map.of("revocartRefundId",refundId.toString(),"reason",reason==null?"Order cancellation":reason)); body.put("receipt",receipt(refundId));
  return client.post().uri("/payments/{id}/refund",paymentRef).header("X-Refund-Idempotency",refundId.toString()).body(body).retrieve().body(Map.class);
 }
 public List<Map<String,Object>> fetchOrdersByReceipt(UUID paymentId){Map<?,?> response=client.get().uri(uriBuilder->uriBuilder.path("/orders").queryParam("receipt",receipt(paymentId)).build()).retrieve().body(Map.class);Object items=response==null?null:response.get("items");if(items instanceof List<?> list){return list.stream().filter(Map.class::isInstance).map(v->(Map<String,Object>)v).toList();}return List.of();}
 public List<Map<String,Object>> fetchOrderPayments(String orderRef){Map<?,?> response=client.get().uri("/orders/{id}/payments",orderRef).retrieve().body(Map.class);Object items=response==null?null:response.get("items");if(items instanceof List<?> list){return list.stream().filter(Map.class::isInstance).map(v->(Map<String,Object>)v).toList();}return List.of();}
 public List<Map<String,Object>> fetchRefunds(String paymentRef){Map<?,?> response=client.get().uri("/payments/{id}/refunds",paymentRef).retrieve().body(Map.class);Object items=response==null?null:response.get("items"); if(items instanceof List<?> list){return list.stream().filter(Map.class::isInstance).map(v->(Map<String,Object>)v).toList();}return List.of();}
 public static long toMinor(BigDecimal amount){return amount.movePointRight(2).longValueExact();}
 private static String receipt(UUID id){String value="rcpt_"+id.toString().replace("-","");return value.substring(0,Math.min(40,value.length()));}
}
