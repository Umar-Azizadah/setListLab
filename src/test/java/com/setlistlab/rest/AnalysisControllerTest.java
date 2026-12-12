package com.setlistlab.rest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.setlistlab.messaging.*;
import com.setlistlab.support.Fixtures;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AnalysisControllerTest {
    @Test void validatesBeforePublishingAndExposesFailedReportsAsHttp200() throws Exception {
        var repository = new ReportRepository(); var codec = new WireCodec();
        RabbitTemplate noConfirm = new RabbitTemplate() {
            @Override public void send(String e,String r,Message m,CorrelationData c) { }
        };
        var controller = new AnalysisController(repository,new RequestPublisher(new ConfirmedMessagePublisher(noConfirm,5),codec),codec);
        var mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new ApiExceptionHandler()).build();
        mvc.perform(post("/api/analyses").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors").isNotEmpty());
        byte[] snapshot = new ObjectMapper().writeValueAsBytes(Fixtures.snapshot(1000,Set.of(),3));
        var failed = mvc.perform(post("/api/analyses").contentType("application/json").content(snapshot))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.acceptanceUncertain").value(true)).andReturn();
        String id = new ObjectMapper().readTree(failed.getResponse().getContentAsByteArray()).path("reportId").asText();
        mvc.perform(get("/api/reports/"+id)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("FAILED"));
        mvc.perform(get("/api/reports/not-a-uuid")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/reports/00000000-0000-0000-0000-000000000000")).andExpect(status().isNotFound());
        assertEquals(ReportStatus.FAILED,repository.find(java.util.UUID.fromString(id)).orElseThrow().view().status());
    }
}
