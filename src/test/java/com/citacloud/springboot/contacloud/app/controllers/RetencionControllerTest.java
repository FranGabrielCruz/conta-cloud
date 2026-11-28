package com.citacloud.springboot.contacloud.app.controllers;
import com.citacloud.springboot.contacloud.app.services.RetencionService;
import org.junit.jupiter.api.Test;import org.springframework.test.web.servlet.setup.MockMvcBuilders;import org.springframework.http.MediaType;import java.util.UUID;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;import static org.mockito.Mockito.*;
class RetencionControllerTest {
 @Test void cambiarEstadoRequiereVersionExplicitaValida()throws Exception{var service=mock(RetencionService.class);var mvc=MockMvcBuilders.standaloneSetup(new RetencionController(service)).build();String url="/api/fiscal/retentions/"+UUID.randomUUID()+"/deactivate";mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content("{\"version\":-1}")).andExpect(status().isBadRequest());verifyNoInteractions(service);}
}
