package biz.craftline.server.feature.audit.application;

import biz.craftline.server.feature.audit.domain.service.AuditEventService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuditCaptureFilterTest {

    @Mock private AuditEventService auditEventService;
    @InjectMocks private AuditCaptureFilter filter;

    @Test
    void recordsSuccessfulCustomerCreate() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/customers");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (req, res) -> ((MockHttpServletResponse) res).setStatus(201);

        filter.doFilter(request, response, chain);

        verify(auditEventService).record(eq("POST /api/customers"), eq("SUCCESS"),
                eq("customers"), isNull(), eq("POST"), eq("/api/customers"), eq(201), isNull());
    }

    @Test
    void skipsSuccessfulLoginPath() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (req, res) -> ((MockHttpServletResponse) res).setStatus(200);

        filter.doFilter(request, response, chain);

        verifyNoInteractions(auditEventService);
    }

    @Test
    void recordsDeniedGet() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/employees/3/history");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (req, res) -> ((MockHttpServletResponse) res).setStatus(403);

        filter.doFilter(request, response, chain);

        verify(auditEventService).record(eq("ACCESS_DENIED"), eq("DENIED"),
                eq("employees"), eq("3"), eq("GET"), eq("/api/employees/3/history"), eq(403), eq("Request denied"));
    }

    @Test
    void skipsSuccessfulGet() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/customers");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (req, res) -> ((MockHttpServletResponse) res).setStatus(200);

        filter.doFilter(request, response, chain);

        verifyNoInteractions(auditEventService);
    }
}
