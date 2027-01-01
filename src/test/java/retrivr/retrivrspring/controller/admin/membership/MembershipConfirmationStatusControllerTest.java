package retrivr.retrivrspring.controller.admin.membership;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.nullValue;

import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import retrivr.retrivrspring.application.service.admin.membership.pass.MembershipPassService;
import retrivr.retrivrspring.domain.entity.membership.enumerate.SubscriptionConfirmationStatus;
import retrivr.retrivrspring.global.auth.AuthOrg;
import retrivr.retrivrspring.global.auth.AuthUser;
import retrivr.retrivrspring.global.config.JacksonConfig;
import retrivr.retrivrspring.presentation.admin.membership.pass.MembershipPassController;
import retrivr.retrivrspring.presentation.admin.membership.pass.res.MembershipStatusSummaryResponse;

class MembershipConfirmationStatusControllerTest {
  @Test
  void currentEndpointReturnsBothFieldsIncludingNull() throws Exception {
    var service = mock(MembershipPassService.class);
    var builder = new Jackson2ObjectMapperBuilder();
    new JacksonConfig().jsonCustomizer().customize(builder);
    var mvc = MockMvcBuilders.standaloneSetup(new MembershipPassController(service))
        .setMessageConverters(new MappingJackson2HttpMessageConverter(builder.build()))
        .setCustomArgumentResolvers(new HandlerMethodArgumentResolver() {
          @Override public boolean supportsParameter(MethodParameter parameter) {
            return parameter.hasParameterAnnotation(AuthOrg.class);
          }
          @Override public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
              NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
            return new AuthUser(1L, "test@example.com");
          }
        }).build();
    when(service.getMembershipStatusSummary(1L)).thenReturn(
        MembershipStatusSummaryResponse.freePlan().withConfirmationStatuses(SubscriptionConfirmationStatus.PENDING, null),
        MembershipStatusSummaryResponse.freePlan().withConfirmationStatuses(SubscriptionConfirmationStatus.SUCCEEDED, SubscriptionConfirmationStatus.FAILED));
    mvc.perform(get("/api/admin/v1/memberships/current"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.subscribed").value(false))
        .andExpect(jsonPath("$.level").value("FREE"))
        .andExpect(jsonPath("$.payedAmount").value(0))
        .andExpect(jsonPath("$.paymentConfirmationStatus").value("PENDING"))
        .andExpect(jsonPath("$.cancellationStatus").value(nullValue()));
    mvc.perform(get("/api/admin/v1/memberships/current"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paymentConfirmationStatus").value("SUCCEEDED"))
        .andExpect(jsonPath("$.cancellationStatus").value("FAILED"));
  }
}
