
package com.revocart.inventoryrefurb.service.impl;

import com.revocart.inventoryrefurb.dto.response.UsedDeviceIntakeReportResponse;
import com.revocart.inventoryrefurb.entity.UsedDeviceCondition;
import com.revocart.inventoryrefurb.entity.UsedDeviceIntake;
import com.revocart.inventoryrefurb.entity.UsedDeviceIntakeStatus;
import com.revocart.inventoryrefurb.entity.UsedDeviceSourceType;
import com.revocart.inventoryrefurb.repository.UsedDeviceIntakeRepository;
import com.revocart.inventoryrefurb.service.UsedDeviceIntakeReportService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class UsedDeviceIntakeReportServiceImpl
        implements UsedDeviceIntakeReportService {

    private final UsedDeviceIntakeRepository intakeRepository;

    public UsedDeviceIntakeReportServiceImpl(
            UsedDeviceIntakeRepository intakeRepository) {
        this.intakeRepository = intakeRepository;
    }

    @Override
    public UsedDeviceIntakeReportResponse getIntakeReport() {

        List<UsedDeviceIntake> intakes = intakeRepository.findAll();

        UsedDeviceIntakeReportResponse response =
                new UsedDeviceIntakeReportResponse();

        response.setTotalIntakes(intakes.size());

        response.setStatusWiseCount(
                calculateStatusWiseCount(intakes)
        );

        response.setSourceWiseCount(
                calculateSourceWiseCount(intakes)
        );

        response.setConditionWiseCount(
                calculateConditionWiseCount(intakes)
        );

        return response;
    }

    private Map<String, Long> calculateStatusWiseCount(
            List<UsedDeviceIntake> intakes) {

        Map<String, Long> result = new LinkedHashMap<>();

        for (UsedDeviceIntakeStatus status :
                UsedDeviceIntakeStatus.values()) {

            long count = intakes.stream()
                    .filter(intake ->
                            intake.getIntakeStatus() == status)
                    .count();

            result.put(status.name(), count);
        }

        return result;
    }

    private Map<String, Long> calculateSourceWiseCount(
            List<UsedDeviceIntake> intakes) {

        Map<String, Long> result = new LinkedHashMap<>();

        for (UsedDeviceSourceType source :
                UsedDeviceSourceType.values()) {

            long count = intakes.stream()
                    .filter(intake ->
                            intake.getSourceType() == source)
                    .count();

            result.put(source.name(), count);
        }

        return result;
    }

    private Map<String, Long> calculateConditionWiseCount(
            List<UsedDeviceIntake> intakes) {

        Map<String, Long> result = new LinkedHashMap<>();

        for (UsedDeviceCondition condition :
                UsedDeviceCondition.values()) {

            long count = intakes.stream()
                    .filter(intake ->
                            intake.getDeviceCondition() == condition)
                    .count();

            result.put(condition.name(), count);
        }

        return result;
    }
}
