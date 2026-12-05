package com.web.nrs.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RolesPermissionsDTO {
    private Long employeeId;
    private String employeeName;
    private String designation;
    private List<String> roles;
    private List<Long> roleIds;
    private Long loginId;
}
