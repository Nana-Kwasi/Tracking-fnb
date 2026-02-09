// package za.co.fnb.travelrequest.integration;

// import com.fasterxml.jackson.databind.JsonNode;
// import com.fasterxml.jackson.databind.ObjectMapper;
// import io.netty.handler.ssl.SslContext;
// import io.netty.handler.ssl.SslContextBuilder;
// import io.netty.handler.ssl.util.InsecureTrustManagerFactory;
// import lombok.extern.slf4j.Slf4j;
// import org.springframework.beans.factory.annotation.Value;
// import org.springframework.http.client.reactive.ReactorClientHttpConnector;
// import org.springframework.scheduling.annotation.Scheduled;
// import org.springframework.stereotype.Component;
// import org.springframework.stereotype.Service;
// import org.springframework.web.reactive.function.client.WebClient;
// import reactor.netty.http.HttpProtocol;
// import reactor.netty.http.client.HttpClient;
// import za.co.fnb.travelrequest.dto.travel.TravelFeedbackRequest;
// import za.co.fnb.travelrequest.enums.TravelFeedback;
// import za.co.fnb.travelrequest.service.TravelService;

// import javax.net.ssl.SSLException;
// import java.util.List;
// import java.util.Objects;
// import java.util.UUID;
// import java.util.concurrent.TimeUnit;

// @Slf4j
// @Component
// public class EmailApprovalService {

//     private final WebClient webClient;
//     private final TravelService travelService;

//     @Value("${mail.cfo.client-key}")
//     private String cfoClientKey;
//     @Value("${mail.buhead.client-key}")
//     private String buHeadClientKey;
//     @Value("${mail.app.sent-from}")
//     private String sentFrom;

//     public EmailApprovalService(
//             TravelService travelService,
//             @Value("${mail.client.server.baseurl}")
//             String clientBaseUrl
//     ) throws SSLException {

//         SslContext sslContext = SslContextBuilder.forClient()
//                 .trustManager(InsecureTrustManagerFactory.INSTANCE)
//                 .build();

//         HttpClient httpClient = HttpClient.create()
//                 .secure(sslContextSpec -> sslContextSpec.sslContext(sslContext));

//         this.webClient = WebClient.builder()
//                 .clientConnector(new ReactorClientHttpConnector(httpClient))
//                 .baseUrl(clientBaseUrl)
//                 .build();

//         this.travelService = travelService;
//     }

//     @Scheduled(fixedDelay = 5, timeUnit = TimeUnit.MINUTES)
//     public void fetchUnprocessedMailResponse(){
//         log.info("checking unprocessed emails");

//         List<String> keys = List.of(cfoClientKey,buHeadClientKey);

//         for(String key: keys){

//             String response = webClient.get()
//                     .uri(uriBuilder -> uriBuilder
//                             .path("/fetch-messages/"+key)
//                             .queryParam("emailStatus", "UNPROCESSED")
//                             .build())
//                     .retrieve()
//                     .bodyToMono(String.class)
//                     .block();

//             log.info("unprocessed mails fetched {}",response);

//             try{
//                 ObjectMapper mapper = new ObjectMapper();
//                 JsonNode root = mapper.readTree(response);
//                 JsonNode records = root.path("records");


//                 for (JsonNode record : records) {

//                     log.info("record details {}",record.toString());

//                     String eid = record.path("eid").asText();
//                     String approvalRequestId = record.path("approvalRequestId").asText();
//                     String remark = record.path("remark").asText();
//                     String decision = record.path("decision").asText();
//                     String replyFrom = record.path("replyFrom").asText();

//                     if (approvalRequestId == null || approvalRequestId.isBlank()) {
//                         log.info(" Skipping email eid:{} ; missing approvalRequestId", eid);
//                         continue;
//                     }

//                     log.info("Processing email eid:{} ; approvalRequestId:{} decision:{}",eid,approvalRequestId,decision);

//                     var decisionMapped = decision.equalsIgnoreCase("APPROVED")
//                             ? TravelFeedback.APPROVED:TravelFeedback.REJECTED;

//                     var feedback = TravelFeedbackRequest.builder()
//                             .feedback(decisionMapped)
//                             .remarks(remark)
//                             .travelId(UUID.fromString(approvalRequestId))
//                             .build();

//                     if(Objects.equals(key, cfoClientKey)){
//                         travelService.cfoApproval(feedback);
//                     } else if (Objects.equals(key,buHeadClientKey)) {
//                         travelService.buHeadApproval(feedback);
//                     }

//                     //mark email as acknowledged
//                     this.acknowledgeEmail(eid);
//                 }
//             } catch (Exception e) {
//                 log.info("Failed to process unprocessed mails:{}",e.getMessage());
//             }
//         }
//     }

//     private void acknowledgeEmail(String eid){
//         log.info("want to mark email {} as acknowledged in the mail service",eid);

//         String response = webClient.post()
//                 .uri("/acknowledge-message/{eid}",eid)
//                 .retrieve()
//                 .bodyToMono(String.class)
//                 .block();

//         log.info("acknowledged mail response here {}",response);
//     }
// }

 
