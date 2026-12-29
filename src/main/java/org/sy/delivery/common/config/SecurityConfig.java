package org.sy.delivery.common.config;

import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.sy.delivery.auth.jwt.JwtAuthenticationFilter;
import org.sy.delivery.auth.jwt.JwtProvider;
import org.sy.delivery.common.ErrorCode;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtProvider jwtProvider;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // 1. JWT 방식에서 쓰지 않는 기능 끄기
                .csrf(csrf -> csrf.disable())
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                // 2. 주소별 출입 규칙 (위에서부터 순서대로 검사)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/v1/auth/**").permitAll()          // 회원가입, 로그인: 누구나
                        .requestMatchers("/swagger-ui/**", "/v3/api-docs/**").permitAll() // API 문서: 누구나
                        .requestMatchers("/error").permitAll()                   // 스프링 기본 에러 응답 경로
                        .requestMatchers("/api/v1/owner/**").hasRole("OWNER")    // 사장님 전용
                        .requestMatchers("/api/v1/rider/**").hasRole("RIDER")    // 라이더 전용
                        .anyRequest().authenticated())                           // 나머지: 로그인만 하면

                // 3. 실패 시 응답을 우리 형식({code, message})으로
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, e) ->
                                writeError(response, ErrorCode.UNAUTHORIZED))    // 401
                        .accessDeniedHandler((request, response, e) ->
                                writeError(response, ErrorCode.FORBIDDEN)))      // 403

                // 4. 우리 JWT 필터를 Spring Security 기본 인증 필터 앞에 끼워 넣기
                .addFilterBefore(new JwtAuthenticationFilter(jwtProvider),
                        UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    // 필터 단계의 실패는 컨트롤러에 닿기 전이라 GlobalExceptionHandler가 처리하지 못한다. 그래서 여기서 직접 응답을 쓴다.
    private void writeError(HttpServletResponse response, ErrorCode code) throws IOException {
        response.setStatus(code.getStatus().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(
                "{\"code\":\"" + code.name() + "\",\"message\":\"" + code.getMessage() + "\"}");
    }
}