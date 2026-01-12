package profile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URL;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyRequestEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyResponseEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dto.ProfileRequest;
import software.amazon.awssdk.profiles.Profile;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

/**
 * Handler for requests to Lambda function.
 */
public class ProfileHandler implements RequestHandler<APIGatewayProxyRequestEvent, APIGatewayProxyResponseEvent> {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Region SEOUL_REGION = Region.AP_NORTHEAST_2;
    private final String BUCKET_NAME = System.getenv("BUCKET_NAME");
    private final S3Presigner presigner = S3Presigner.builder()
            .region(SEOUL_REGION)
            .build();


    @Override
    public APIGatewayProxyResponseEvent handleRequest(APIGatewayProxyRequestEvent request, Context context) {

        APIGatewayProxyResponseEvent response = new APIGatewayProxyResponseEvent();
        HashMap<String, String> header = new HashMap<>();
        header.put("Content-Type", "application/json");
        response.withHeaders(header);

        try {
            String body = request.getBody();
            if(body == null || body.isEmpty()) {
                response.withStatusCode(400);
                response.withBody("{\"message\": \"Empty request body\"}");
                return response;
            }
            ProfileRequest profile = objectMapper.readValue(body, ProfileRequest.class);
            if (profile.userId() == null || profile.filename() == null) {
                response.setStatusCode(400);
                response.setBody("{\"message\": \"userId and filename are required\"}");
                return response;
            }
            String objectKey =  profile.userId()+"/"+profile.filename();

            PutObjectRequest objectRequest = PutObjectRequest.builder()
                    .bucket(BUCKET_NAME)
                    .key(objectKey)
                    .contentType("image/jpeg")
                    .build();

            PutObjectPresignRequest presignRequest = PutObjectPresignRequest.builder()
                    .signatureDuration(Duration.ofMinutes(10))
                    .putObjectRequest(objectRequest)
                    .build();
            // URL 발급
            PresignedPutObjectRequest presignedRequest = presigner.presignPutObject(presignRequest);
            String uploadUrl = presignedRequest.url().toString();

            // 응답 생성
            Map<String, String> responseBody = new HashMap<>();
            responseBody.put("uploadUrl", uploadUrl);
            responseBody.put("objectKey", objectKey);
            response.setStatusCode(200);

            // 응답
            response.setBody(objectMapper.writeValueAsString(responseBody));

        } catch (Exception e) {
            context.getLogger().log("Error: " + e.getMessage());
            response.withStatusCode(500);
            response.withBody("{\"message\": \"Error: " + e.getMessage() + "\"}");
        }


        return response;
    }
}
