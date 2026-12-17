
package com.revocart.inventoryrefurb.dto.response;

import java.util.Map;

public class UsedDeviceIntakeReportResponse {

    private long totalIntakes;

    private Map<String, Long> statusWiseCount;
    private Map<String, Long> sourceWiseCount;
    private Map<String, Long> conditionWiseCount;

    public UsedDeviceIntakeReportResponse() {
    }

    public long getTotalIntakes() {
        return totalIntakes;
    }

    public void setTotalIntakes(long totalIntakes) {
        this.totalIntakes = totalIntakes;
    }

    public Map<String, Long> getStatusWiseCount() {
        return statusWiseCount;
    }

    public void setStatusWiseCount(Map<String, Long> statusWiseCount) {
        this.statusWiseCount = statusWiseCount;
    }

    public Map<String, Long> getSourceWiseCount() {
        return sourceWiseCount;
    }

    public void setSourceWiseCount(Map<String, Long> sourceWiseCount) {
        this.sourceWiseCount = sourceWiseCount;
    }

    public Map<String, Long> getConditionWiseCount() {
        return conditionWiseCount;
    }

    public void setConditionWiseCount(
            Map<String, Long> conditionWiseCount) {
        this.conditionWiseCount = conditionWiseCount;
    }
}
