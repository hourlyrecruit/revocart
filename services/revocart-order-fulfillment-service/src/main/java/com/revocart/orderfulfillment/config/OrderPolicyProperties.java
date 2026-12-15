package com.revocart.orderfulfillment.config;
import org.springframework.boot.context.properties.ConfigurationProperties;
import java.util.List;

@ConfigurationProperties(prefix="revocart.order")
public class OrderPolicyProperties {
    private int returnWindowDays = 30;
    private List<String> cancellationCutoffStatuses = List.of("PENDING_PAYMENT","CONFIRMED");
    public int getReturnWindowDays(){return returnWindowDays;} public void setReturnWindowDays(int v){returnWindowDays=v;}
    public List<String> getCancellationCutoffStatuses(){return cancellationCutoffStatuses;} public void setCancellationCutoffStatuses(List<String> v){cancellationCutoffStatuses=v;}
}
