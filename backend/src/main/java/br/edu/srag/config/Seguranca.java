package br.edu.srag.config;

import br.edu.srag.excecao.Tratamento;
import br.edu.srag.repository.UsuarioRepository;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.context.annotation.*;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;

@Configuration
@SecurityScheme(name="jwt", type=SecuritySchemeType.HTTP, scheme="bearer", bearerFormat="JWT",
    description="Token JWT obtido em POST /api/login. Envie no cabeçalho Authorization: Bearer <token>. Validade de 30 minutos; renove com POST /api/refresh.")
public class Seguranca {
    @Bean SecretKey chave(@Value("${SRAG_JWT_SECRET:}") String segredo) {
        byte[] bytes = segredo.getBytes(StandardCharsets.UTF_8);
        if (bytes.length == 0) {
            bytes = new byte[32];
            new SecureRandom().nextBytes(bytes);
        }
        if (bytes.length < 32) throw new IllegalArgumentException("SRAG_JWT_SECRET exige ao menos 32 bytes.");
        return new SecretKeySpec(bytes, "HmacSHA256");
    }
    @Bean BCryptPasswordEncoder senhas() { return new BCryptPasswordEncoder(12); }

    /**
     * Além de assinatura, emissor e validade, o token só vale se o usuário ainda existir, estiver ativo e
     * tiver o mesmo perfil do token. Assim, desativar uma conta ou trocar o perfil vale na hora, sem
     * esperar os 30 minutos do token. A conferência é uma consulta por chave primária por requisição.
     */
    @Bean JwtDecoder decoder(SecretKey chave, UsuarioRepository usuarios) {
        var decoder = NimbusJwtDecoder.withSecretKey(chave).build();
        OAuth2TokenValidator<Jwt> usuarioVigente = jwt -> {
            try {
                var u = usuarios.porId(Long.parseLong(jwt.getSubject()));
                if (u.isPresent() && u.get().ativo() && u.get().perfil().equals(jwt.getClaimAsString("scope")))
                    return OAuth2TokenValidatorResult.success();
            } catch (NumberFormatException e) {
                // subject inválido: cai na recusa abaixo
            }
            return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token",
                "Usuário inexistente, desativado ou com perfil alterado.", null));
        };
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefaultWithIssuer("regulacao-srag"), usuarioVigente));
        return decoder;
    }

    @Bean SecurityFilterChain acesso(HttpSecurity http, tools.jackson.databind.ObjectMapper json, Limites limites) throws Exception {
        return http.csrf(c -> c.disable())
            .addFilterAfter(limites.porUsuario(), BearerTokenAuthenticationFilter.class)
            .headers(h -> h.referrerPolicy(r -> r.policy(
                    org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                .addHeaderWriter(politicaDeConteudo()))
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a.requestMatchers("/api/login", "/api/refresh", "/api/logout").permitAll()
                .requestMatchers("/api/auditoria/**", "/api/auditoria", "/api/usuarios/**", "/api/usuarios",
                    "/api/dashboard").hasAuthority("SCOPE_GESTOR")
                .requestMatchers("/api/**").authenticated().anyRequest().permitAll())
            .oauth2ResourceServer(r -> r.jwt(Customizer.withDefaults())
                .bearerTokenResolver(semTokenNasRotasPublicas())
                .authenticationEntryPoint((req,res,erro) -> {
                    res.setHeader("WWW-Authenticate","Bearer");
                    problema(json,req,res,HttpStatus.UNAUTHORIZED);
                })
                .accessDeniedHandler((req,res,erro) -> problema(json,req,res,HttpStatus.FORBIDDEN))).build();
    }
    /**
     * Content-Security-Policy da aplicação: só recursos da própria origem (a fonte também é local), nada de
     * plugins, frames ou base alterada. O token de acesso vive na memória da página, então esta política reduz
     * o estrago de uma eventual injeção de script. O Swagger UI e a documentação OpenAPI ficam de fora, pois o
     * Swagger depende de scripts e estilos inline que a política bloquearia.
     */
    private static org.springframework.security.web.header.HeaderWriter politicaDeConteudo() {
        var escritor = new org.springframework.security.web.header.writers.StaticHeadersWriter("Content-Security-Policy",
            "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; font-src 'self'; "
            + "connect-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'");
        org.springframework.security.web.util.matcher.RequestMatcher aplicacao = req -> {
            String caminho = req.getRequestURI();
            return !caminho.startsWith("/swagger-ui") && !caminho.startsWith("/v3/api-docs");
        };
        return new org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter(aplicacao, escritor);
    }

    /**
     * Login, refresh e logout são públicos e não leem o Authorization. Sem isto, um cliente que renova a sessão
     * porque o token de acesso expirou receberia 401 do filtro do JWT antes de chegar ao refresh.
     */
    private static org.springframework.security.oauth2.server.resource.web.BearerTokenResolver semTokenNasRotasPublicas() {
        var padrao = new org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver();
        return req -> {
            String caminho = req.getRequestURI();
            return "/api/login".equals(caminho) || "/api/refresh".equals(caminho) || "/api/logout".equals(caminho)
                ? null : padrao.resolve(req);
        };
    }
    /** Responde 401/403 no mesmo formato RFC 7807 do {@link Tratamento}. */
    private static void problema(tools.jackson.databind.ObjectMapper json, HttpServletRequest req,
            HttpServletResponse res, HttpStatus status) throws java.io.IOException {
        var corpo = Tratamento.problema(status, Tratamento.detalhePadrao(status), req.getRequestURI());
        res.setStatus(status.value());
        res.setContentType("application/problem+json");
        res.setCharacterEncoding("UTF-8");
        res.getWriter().write(json.writeValueAsString(corpo));
    }
}
