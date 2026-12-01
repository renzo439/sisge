package com.sisge.ms.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.sisge.ms.dto.dashboard.DashboardDtos;
import com.sisge.ms.exception.ApiException;
import com.sisge.ms.security.CurrentUser;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTests {
    @Mock
    private JdbcTemplate jdbc;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void returnsReplacementMetricsForAuthorizedOrganization() {
        CurrentUser user = new CurrentUser(1L, "user@example.com", Set.of(),
                Map.of(10L, Set.of("DASHBOARD_VER")), false);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(2L);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenReturn(List.of(new DashboardDtos.CountItem("2026", 2L)))
                .thenReturn(List.of(new DashboardDtos.CountItem("Hospital A (6118)", 2L)))
                .thenReturn(List.of(new DashboardDtos.CountItem("Enfermería", 2L)))
                .thenReturn(List.of(new DashboardDtos.CountItem("Médica", 2L)))
                .thenReturn(List.of(new DashboardDtos.CountItem("2026-11-16", 2L)));

        DashboardDtos.Reemplazos result = new DashboardService(jdbc)
                .reemplazos(10L, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));

        assertEquals(10L, result.organizacionId());
        assertEquals(2L, result.total());
        assertEquals("2026", result.porAnio().get(0).label());
        assertEquals("Hospital A (6118)", result.porHospital().get(0).label());
        assertEquals("Enfermería", result.porFuncion().get(0).label());
        assertEquals("Médica", result.porTipoLicencia().get(0).label());
        assertEquals("2026-11-16", result.porFechaCarga().get(0).label());
    }

    @Test
    void requiresOrganizationForNonGlobalUser() {
        CurrentUser user = new CurrentUser(1L, "user@example.com", Set.of(),
                Map.of(10L, Set.of("DASHBOARD_VER")), false);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));

        ApiException ex = assertThrows(ApiException.class,
                () -> new DashboardService(jdbc).reemplazos(null, null, null));
        assertEquals("organizacionId is required", ex.getMessage());
    }

    @Test
    void rejectsInvalidDateRange() {
        CurrentUser user = new CurrentUser(1L, "admin@example.com", Set.of("DASHBOARD_VER"), Map.of(), true);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));

        ApiException ex = assertThrows(ApiException.class,
                () -> new DashboardService(jdbc).reemplazos(null, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 1, 1)));
        assertEquals("desde must be before or equal to hasta", ex.getMessage());
    }
}
