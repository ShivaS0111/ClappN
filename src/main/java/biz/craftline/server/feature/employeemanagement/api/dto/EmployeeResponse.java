package biz.craftline.server.feature.employeemanagement.api.dto;

import lombok.Data;
import java.util.List;

@Data
public class EmployeeResponse {
    private Long id;
    private String name;

    private String firstName;
    private String lastName;
    private String surName;

    private String employeeCode;
    private Long userId;
    private Long roleId;
    private Long storeId;
    private List<Long> roleIds;
    private List<String> roleNames;
    private List<Long> storeIds;
    private Boolean businessWide;
    private Long businessId;

    private String email;
    private String phone;

    private String joinDate;
    private String leaveDate;

    private String jobTitle;
    private String status;
}

