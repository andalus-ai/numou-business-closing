package tech.kayys.numou.businessclosing.domain;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class ClosingDefinitionsTest {
    @Test
    void scopeAndRequirementRequireTenantAndStableCodes() {
        var scope = new ClosingScope(ClosingScopeId.newId(), "tenant-1", "business-1",
                "calendar-1", "BRANCH-01", "Bandung Branch", true);
        var requirement = new ClosingRequirement(ClosingRequirementId.newId(), "tenant-1",
                "calendar-1", scope.code(), "CASH_RECON", "Cash reconciliation completed", true, 10);

        assertEquals("BRANCH-01", scope.code());
        assertEquals("CASH_RECON", requirement.code());
        assertThrows(IllegalArgumentException.class, () -> new ClosingRequirement(
                ClosingRequirementId.newId(), "tenant-1", "calendar-1", "BRANCH-01",
                "INVALID", "Invalid sequence", true, -1));
    }
}
