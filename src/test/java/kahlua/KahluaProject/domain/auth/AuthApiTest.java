package kahlua.KahluaProject.domain.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import kahlua.KahluaProject.domain.auth.controller.AuthController;
import kahlua.KahluaProject.domain.auth.service.AuthService;
import kahlua.KahluaProject.domain.user.controller.UserController;
import kahlua.KahluaProject.domain.user.entity.LoginType;
import kahlua.KahluaProject.domain.user.entity.User;
import kahlua.KahluaProject.domain.user.entity.UserType;
import kahlua.KahluaProject.domain.user.repository.UserRepository;
import kahlua.KahluaProject.domain.user.service.SocialLoginService;
import kahlua.KahluaProject.domain.user.service.UserService;
import kahlua.KahluaProject.global.config.SecurityConfig;
import kahlua.KahluaProject.global.exception.ExceptionAdvice;
import kahlua.KahluaProject.global.redis.RedisClient;
import kahlua.KahluaProject.global.security.AuthDetailsService;
import kahlua.KahluaProject.global.security.ExceptionFilter;
import kahlua.KahluaProject.global.security.google.GoogleClient;
import kahlua.KahluaProject.global.security.google.dto.GoogleProfile;
import kahlua.KahluaProject.global.security.jwt.JwtAccessDeniedHandler;
import kahlua.KahluaProject.global.security.jwt.JwtAuthenticationHandler;
import kahlua.KahluaProject.global.security.jwt.JwtFilter;
import kahlua.KahluaProject.global.security.jwt.JwtProvider;
import kahlua.KahluaProject.global.security.kakao.KakaoClient;
import kahlua.KahluaProject.global.security.kakao.dto.KakaoProfile;
import kahlua.KahluaProject.global.service.DiscordService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springdoc.core.configuration.SpringDocConfiguration;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springdoc.webmvc.core.configuration.SpringDocWebMvcConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.method.HandlerMethod;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// DB, Redis, 카카오/구글 서버는 모두 mock으로 대체하여 외부 연결 없이 검증한다.
@WebMvcTest(properties = {
        "jwt.secret=dGVzdC1vbmx5LXNlY3JldC1rZXktZm9yLWF1dGgtYXBpLXRlc3QtMDEyMzQ1Njc4OQ==",
        "GOOGLE_LOCAL_CLIENT_ID=test", "GOOGLE_LOCAL_CLIENT_SECRET=test",
        "GOOGLE_CLIENT_ID=test", "GOOGLE_CLIENT_SECRET=test"
})
@ContextConfiguration(classes = {
        AuthController.class, UserController.class,
        AuthService.class, SocialLoginService.class, UserService.class,
        SecurityConfig.class, JwtFilter.class, JwtProvider.class, ExceptionFilter.class, AuthDetailsService.class,
        JwtAccessDeniedHandler.class, JwtAuthenticationHandler.class, ExceptionAdvice.class
})
@ImportAutoConfiguration({SpringDocConfiguration.class, SpringDocConfigProperties.class, SpringDocWebMvcConfiguration.class})
@DisplayName("인증 API 테스트")
class AuthApiTest {

    private static final String EMAIL = "kahlua@kahlua.com";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JwtProvider jwtProvider;

    @MockBean
    private UserRepository userRepository;
    @MockBean
    private RedisClient redisClient;
    @MockBean
    private KakaoClient kakaoClient;
    @MockBean
    private GoogleClient googleClient;
    @MockBean
    private DiscordService discordService;

    @ParameterizedTest
    @ValueSource(strings = {"/v1/auth/sign-up", "/v1/auth/sign-in"})
    @DisplayName("일반 회원가입/로그인 API가 존재하지 않는지 확인하는 테스트")
    void generalAuthApiRemoved(String path) throws Exception {
        //given
        String body = """
                {"email": "kahlua@kahlua.com", "password": "pw", "passwordCheck": "pw", "userType": "GENERAL"}
                """;

        //when, then
        // 기존 로그인 API도 사용자가 없으면 404를 반환하므로, 컨트롤러에 매핑되지 않는 것까지 확인한다.
        mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound())
                .andExpect(result -> assertThat(result.getHandler()).isNotInstanceOf(HandlerMethod.class));
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Swagger 명세에 일반 회원가입/로그인만 제거되고 나머지 인증 API는 유지되는지 확인하는 테스트")
    void swaggerSpec() throws Exception {
        //when
        String json = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        //then
        JsonNode spec = objectMapper.readTree(json);
        assertThat(spec.path("paths").fieldNames()).toIterable()
                .filteredOn(path -> path.startsWith("/v1/auth"))
                .containsExactlyInAnyOrder(
                        "/v1/auth/google/sign-in", "/v1/auth/kakao/sign-in",
                        "/v1/auth/sign-out", "/v1/auth/recreate", "/v1/auth/withdraw");
        assertThat(spec.path("components").path("schemas").fieldNames()).toIterable()
                .contains("SignInResponse", "TokenResponse")
                .doesNotContain("SignInRequest", "SignUpRequest", "회원가입 요청 DTO");
    }

    @Test
    @DisplayName("카카오 로그인으로 신규 회원이 가입되고 토큰이 발급되는지 확인하는 테스트")
    void kakaoSignIn() throws Exception {
        //given
        KakaoProfile profile = objectMapper.readValue(
                "{\"kakao_account\": {\"email\": \"" + EMAIL + "\"}}", KakaoProfile.class);
        given(kakaoClient.getMemberInfo(any())).willReturn(profile);
        given(userRepository.findByEmailAndDeletedAtIsNull(EMAIL)).willReturn(Optional.empty());
        given(userRepository.save(any(User.class))).willAnswer(invocation -> invocation.getArgument(0));

        //when, then
        mockMvc.perform(post("/v1/auth/kakao/sign-in").param("code", "code").param("redirectUri", "uri"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(EMAIL))
                .andExpect(jsonPath("$.role").value("GENERAL"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty());
        verify(redisClient).setValue(eq(EMAIL), anyString(), anyLong());
    }

    @Test
    @DisplayName("구글 로그인으로 신규 회원이 가입되고 토큰이 발급되는지 확인하는 테스트")
    void googleSignIn() throws Exception {
        //given
        GoogleProfile profile = objectMapper.readValue("{\"email\": \"" + EMAIL + "\"}", GoogleProfile.class);
        given(googleClient.getMemberInfo(any())).willReturn(profile);
        given(userRepository.findByEmailAndDeletedAtIsNull(EMAIL)).willReturn(Optional.empty());
        given(userRepository.save(any(User.class))).willAnswer(invocation -> invocation.getArgument(0));

        //when, then
        mockMvc.perform(post("/v1/auth/google/sign-in").param("code", "code").param("redirectUri", "uri"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(EMAIL))
                .andExpect(jsonPath("$.role").value("GENERAL"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty());
        verify(redisClient).setValue(eq(EMAIL), anyString(), anyLong());
    }

    @ParameterizedTest
    @EnumSource(LoginType.class)
    @DisplayName("기존 일반 회원을 포함한 모든 회원이 탈퇴할 수 있는지 확인하는 테스트")
    void withdraw(LoginType loginType) throws Exception {
        //given
        User user = createMockUser(loginType);
        String token = jwtProvider.createAccessToken(user);

        //when, then
        mockMvc.perform(delete("/v1/auth/withdraw").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("회원탈퇴가 성공적으로 처리되었습니다."));
        verify(userRepository).delete(user);
        verify(redisClient).deleteValue(EMAIL);
        verify(redisClient).setValue(eq(token), eq("logout"), anyLong());
    }

    @Test
    @DisplayName("로그아웃 시 Redis의 토큰이 무효화되는지 확인하는 테스트")
    void signOut() throws Exception {
        //given
        String token = jwtProvider.createAccessToken(createMockUser(LoginType.KAKAO));

        //when, then
        mockMvc.perform(post("/v1/auth/sign-out").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("로그아웃이 성공적으로 처리되었습니다."));
        verify(redisClient).deleteValue(EMAIL);
        verify(redisClient).setValue(eq(token), eq("logout"), anyLong());
    }

    @Test
    @DisplayName("Refresh Token으로 토큰이 재발급되는지 확인하는 테스트")
    void recreate() throws Exception {
        //given
        String refreshToken = jwtProvider.createToken(createMockUser(LoginType.GOOGLE)).getRefreshToken();
        given(redisClient.getValue(EMAIL)).willReturn(refreshToken);

        //when, then
        mockMvc.perform(get("/v1/auth/recreate").header("Authorization", "Bearer " + refreshToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").value(refreshToken));
    }

    @Test
    @DisplayName("회원 정보 조회에 JWT 인증이 적용되는지 확인하는 테스트")
    void getUser() throws Exception {
        //given
        String token = jwtProvider.createAccessToken(createMockUser(LoginType.KAKAO));

        //when, then
        mockMvc.perform(get("/v1/user"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/v1/user").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.email").value(EMAIL));
    }

    private User createMockUser(LoginType loginType) {
        User user = User.builder()
                .email(EMAIL)
                .userType(UserType.KAHLUA)
                .loginType(loginType)
                .build();
        given(userRepository.findByEmailAndDeletedAtIsNull(EMAIL)).willReturn(Optional.of(user));
        return user;
    }
}
