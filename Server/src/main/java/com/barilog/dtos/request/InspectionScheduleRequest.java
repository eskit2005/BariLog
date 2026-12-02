package com.barilog.dtos.request;

import lombok.Data;

import java.time.LocalDate;

@Data
public class InspectionScheduleRequest {

    private LocalDate moveInInspectionDate;
    private String moveInInspectionStatus;
    private String moveInInspectionNotes;

    private LocalDate moveOutInspectionDate;
    private String moveOutInspectionStatus;
    private String moveOutInspectionNotes;
}
