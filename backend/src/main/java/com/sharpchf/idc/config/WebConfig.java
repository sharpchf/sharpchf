package com.sharpchf.idc.config;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.sharpchf.idc.common.ApiResult;
import com.sharpchf.idc.common.Auth;
import com.sharpchf.idc.common.BizException;
import com.sharpchf.idc.common.CurrentUser;
import com.sharpchf.idc.common.Trace;
import com.sharpchf.idc.common.Vals;
import com.sharpchf.idc.db.Db;
import com.sharpchf.idc.security.JwtService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Configuration
public class WebConfig implements WebMvcConfigurer {
    private final JwtService jwt;
    private final Db db;
    private final JdbcTemplate jdbc;
    private final String fileDir;

    public WebConfig(JwtService jwt, Db db, JdbcTemplate jdbc, @Value("${idc.file-dir}") String fileDir) {
        this.jwt = jwt;
        this.db = db;
        this.jdbc = jdbc;
        this.fileDir = fileDir.endsWith("/") ? fileDir : fileDir + "/";
    }

    @Bean
    public Jackson2ObjectMapperBuilder jackson2ObjectMapperBuilder() {
        JavaTimeModule time = new JavaTimeModule();
        time.addSerializer(LocalDateTime.class, new JsonSerializer<>() {
            @Override
            public void serialize(LocalDateTime value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
                gen.writeString(value.format(Vals.DT));
            }
        });
        time.addSerializer(LocalDate.class, new JsonSerializer<>() {
            @Override
            public void serialize(LocalDate value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
                gen.writeString(value.format(Vals.DAY));
            }
        });
        time.addSerializer(BigDecimal.class, new JsonSerializer<>() {
            @Override
            public void serialize(BigDecimal value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
                gen.writeString(value.toPlainString());
            }
        });
        return new Jackson2ObjectMapperBuilder().modules(time);
    }

    @Bean
    public FilterRegistrationBean<CorsFilter> corsFilter() {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOriginPatterns(List.of("*"));
        cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("*"));
        cfg.setExposedHeaders(List.of("*"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cfg);
        FilterRegistrationBean<CorsFilter> bean = new FilterRegistrationBean<>(new CorsFilter(source));
        bean.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return bean;
    }

    @Bean
    public FilterRegistrationBean<OncePerRequestFilter> traceFilter() {
        FilterRegistrationBean<OncePerRequestFilter> bean = new FilterRegistrationBean<>(new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull FilterChain chain) throws IOException, jakarta.servlet.ServletException {
                String id = request.getHeader("X-Request-Id");
                if (id == null || id.isBlank()) {
                    id = Trace.fresh();
                }
                Trace.set(id);
                response.setHeader("X-Trace-Id", id);
                try {
                    chain.doFilter(request, response);
                } finally {
                    Trace.clear();
                    Auth.clear();
                }
            }
        });
        bean.setOrder(Ordered.HIGHEST_PRECEDENCE + 1);
        return bean;
    }

    @Bean
    public FilterRegistrationBean<OncePerRequestFilter> idempotencyFilter() {
        FilterRegistrationBean<OncePerRequestFilter> bean = new FilterRegistrationBean<>(new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull FilterChain chain) throws IOException, jakarta.servlet.ServletException {
                String key = request.getHeader("Idempotency-Key");
                boolean write = "POST".equalsIgnoreCase(request.getMethod()) || "PUT".equalsIgnoreCase(request.getMethod());
                if (!write || key == null || key.isBlank()) {
                    chain.doFilter(request, response);
                    return;
                }
                if (key.length() > 120) {
                    throw BizException.of(10001, "Idempotency-Key 过长");
                }
                Map<String, Object> hit = db.one("SELECT response_body FROM sys_idem WHERE idem_key = ?", key);
                if (hit != null && hit.get("responseBody") != null) {
                    response.setStatus(200);
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write(String.valueOf(hit.get("responseBody")));
                    return;
                }
                ContentCachingResponseWrapper wrapped = new ContentCachingResponseWrapper(response);
                chain.doFilter(request, wrapped);
                byte[] body = wrapped.getContentAsByteArray();
                String text = new String(body, StandardCharsets.UTF_8);
                if (text.contains("\"code\":0") || text.contains("\"code\": 0")) {
                    jdbc.update("INSERT INTO sys_idem(idem_key, response_body, created_at) VALUES (?,?,?)", key, text, TimestampNow.now());
                }
                wrapped.copyBodyToResponse();
            }
        });
        bean.setOrder(Ordered.HIGHEST_PRECEDENCE + 2);
        return bean;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull Object handler) {
                String uri = request.getRequestURI();
                if ("OPTIONS".equalsIgnoreCase(request.getMethod()) || uri.startsWith("/files/") || uri.equals("/api/sys/auth/login") || uri.equals("/api/sys/auth/captcha") || uri.equals("/api/sys/auth/forgot") || uri.equals("/api/sys/auth/reset") || uri.equals("/api/health")) {
                    return true;
                }
                if (!uri.startsWith("/api/")) {
                    return true;
                }
                String header = request.getHeader("Authorization");
                if (header == null || !header.startsWith("Bearer ")) {
                    throw BizException.of(20001, "未登录或令牌失效");
                }
                String account = jwt.verify(header.substring(7).trim());
                Map<String, Object> user = db.one("SELECT * FROM sys_user WHERE account = ?", account);
                if (user == null || "DISABLED".equals(user.get("status"))) {
                    throw BizException.of(20002, "账号已停用");
                }
                Object locked = user.get("lockedUntil");
                if (locked != null && String.valueOf(locked).compareTo(Vals.now().format(Vals.DT)) > 0) {
                    throw BizException.of(20004, "账号已锁定，请 30 分钟后再试或联系管理员解锁");
                }
                List<Map<String, Object>> roles = db.list("SELECT role_code FROM sys_user_role WHERE user_id = ?", Long.valueOf(String.valueOf(user.get("id"))));
                CurrentUser cur = new CurrentUser();
                cur.id = Long.parseLong(String.valueOf(user.get("id")));
                cur.account = account;
                cur.name = String.valueOf(user.get("userName"));
                cur.dept = Vals.text(user.get("deptCode"));
                cur.team = Vals.text(user.get("teamCode"));
                cur.scope = String.valueOf(user.get("dataScope"));
                cur.roles = roles.stream().map(r -> String.valueOf(r.get("roleCode"))).collect(java.util.stream.Collectors.toSet());
                cur.priceVisible = cur.admin() || !(cur.roles.stream().allMatch(r -> r.equals("REPORTER") || r.equals("TEAM_LEAD")));
                if (cur.roles.isEmpty()) {
                    cur.priceVisible = false;
                }
                if (cur.has("REPORTER") || cur.has("TEAM_LEAD")) {
                    boolean onlyShop = cur.roles.stream().allMatch(r -> Set.of("REPORTER", "TEAM_LEAD").contains(r));
                    cur.priceVisible = !onlyShop;
                }
                Auth.set(cur);
                if (!"GET".equalsIgnoreCase(request.getMethod()) && cur.readOnly() && !uri.equals("/api/sys/password")) {
                    throw BizException.of(20002, "管理层账号仅可查询");
                }
                return true;
            }
        }).addPathPatterns("/api/**");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/files/**").addResourceLocations("file:" + fileDir);
    }

    /** 避免 java.sql.Timestamp 直接出现在过滤器里时的导入噪音。 */
    static final class TimestampNow {
        static java.sql.Timestamp now() {
            return java.sql.Timestamp.valueOf(Vals.now());
        }
    }
}

@RestControllerAdvice
class ApiExceptionHandler {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(BizException.class)
    public ApiResult biz(BizException ex) {
        return ApiResult.fail(ex.code, ex.getMessage());
    }

    @ExceptionHandler(org.springframework.web.bind.MethodArgumentNotValidException.class)
    public ApiResult valid(org.springframework.web.bind.MethodArgumentNotValidException ex) {
        return ApiResult.fail(10001, "参数缺失或格式错误");
    }

    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    public ApiResult body(Exception ex) {
        return ApiResult.fail(10001, "请求体不是合法的 JSON");
    }

    @ExceptionHandler(Exception.class)
    public ApiResult other(Exception ex) {
        log.error("trace {} system error", Trace.id(), ex);
        return ApiResult.fail(50001, "系统内部异常，请携带追踪号联系管理员");
    }
}

class MaskSupport {
    private MaskSupport() {}

    static boolean priceKey(String key) {
        String k = key.toLowerCase(java.util.Locale.ROOT);
        return k.contains("amount") || k.contains("price") || k.equals("creditlimit");
    }
}
