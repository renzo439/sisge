package com.sisge.ms.service;

import com.sisge.ms.dto.dashboard.DashboardDtos;
import com.sisge.ms.exception.ApiException;
import com.sisge.ms.security.CurrentUser;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DashboardService {
    private final JdbcTemplate jdbc;

    public DashboardService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public DashboardDtos.Reemplazos reemplazos(Long organizacionId, LocalDate desde, LocalDate hasta) {
        CurrentUser user = CurrentUser.get();
        if (!user.global() && organizacionId == null) {
            throw ApiException.bad("organizacionId is required");
        }
        if (organizacionId != null) {
            user.requireForOrganization(organizacionId, "DASHBOARD_VER");
        } else {
            user.requireGlobal("DASHBOARD_VER");
        }
        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            throw ApiException.bad("desde must be before or equal to hasta");
        }

        Where where = where(organizacionId, desde, hasta);
        long total = jdbc.queryForObject("SELECT COUNT(*) FROM reemplazantes_historico h" + where.sql,
                Long.class, where.params());
        return new DashboardDtos.Reemplazos(organizacionId, total,
                grouped("YEAR(h.periodo_desde)", "anio", where),
                grouped("COALESCE(NULLIF(CONCAT(COALESCE(h.hospital_nombre,''), CASE WHEN h.udeo IS NULL OR h.udeo = '' THEN '' ELSE CONCAT(' (', h.udeo, ')') END),''), 'Sin hospital')", "hospital", where),
                grouped("COALESCE(NULLIF(h.funcion_titular,''), 'Sin función')", "funcion", where),
                grouped("COALESCE(NULLIF(h.tipo_licencia,''), 'Sin tipo')", "tipo_licencia", where),
                grouped("DATE(h.fecha_cierre)", "fecha_carga", where));
    }

    private List<DashboardDtos.CountItem> grouped(String expression, String alias, Where where) {
        String sql = "SELECT " + expression + " AS " + alias + ", COUNT(*) AS total FROM reemplazantes_historico h"
                + where.sql + " GROUP BY " + expression + " ORDER BY total DESC, " + alias + " ASC";
        return jdbc.query(sql, (rs, rowNum) -> new DashboardDtos.CountItem(label(rs.getObject(alias)), rs.getLong("total")), where.params());
    }

    private Where where(Long organizacionId, LocalDate desde, LocalDate hasta) {
        StringBuilder sql = new StringBuilder(" WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (organizacionId != null) {
            sql.append(" AND h.organizacion_id = ?");
            params.add(organizacionId);
        }
        if (desde != null) {
            sql.append(" AND h.fecha_cierre >= ?");
            params.add(Date.valueOf(desde.atStartOfDay().toLocalDate()));
        }
        if (hasta != null) {
            sql.append(" AND h.fecha_cierre < ?");
            params.add(Date.valueOf(hasta.plusDays(1).atStartOfDay().toLocalDate()));
        }
        return new Where(sql.toString(), params.toArray());
    }

    private String label(Object value) {
        if (value == null) return "Sin dato";
        if (value instanceof Date date) return date.toLocalDate().toString();
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? "Sin dato" : text;
    }

    private record Where(String sql, Object[] params) {}
}
