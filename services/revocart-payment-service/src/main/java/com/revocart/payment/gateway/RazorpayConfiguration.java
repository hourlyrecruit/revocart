package com.revocart.payment.gateway;
import org.springframework.boot.context.properties.EnableConfigurationProperties; import org.springframework.context.annotation.Bean; import org.springframework.context.annotation.Configuration; import org.springframework.web.client.RestClient;
@Configuration @EnableConfigurationProperties(RazorpayProperties.class)
public class RazorpayConfiguration {
 @Bean RestClient razorpayRestClient(RazorpayProperties p){return RestClient.builder().baseUrl(p.getBaseUrl()).defaultHeaders(h->{if(p.getKeyId()!=null&&!p.getKeyId().isBlank())h.setBasicAuth(p.getKeyId(),p.getKeySecret()==null?"":p.getKeySecret());h.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);}).build();}
}
