package com.sisge.ms.dto.dashboard;

import java.util.List;

public final class DashboardDtos {
    private DashboardDtos() {}

    public record CountItem(String label, long total) {}

    public record Reemplazos(Long organizacionId, long total,
            List<CountItem> porAnio, List<CountItem> porHospital,
            List<CountItem> porFuncion, List<CountItem> porTipoLicencia,
            List<CountItem> porFechaCarga) {}
}
