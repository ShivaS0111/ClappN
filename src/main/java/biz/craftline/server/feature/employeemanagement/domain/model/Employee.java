package biz.craftline.server.feature.employeemanagement.domain.model;

import lombok.Data;
import java.util.List;

@Data
public class Employee {
    /** Membership id (API primary key). */
    private Long id;
    private String employeeCode;
    private String name;

    private String firstName;
    private String lastName;
    private String surName;

    private Long userId;
    private Long roleId;
    private Long storeId;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private List<Long> roleIds;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private List<String> roleNames;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private List<Long> storeIds;
    private Long businessId;

    private String email;
    private String phone;

    private String joinDate;
    private String leaveDate;

    private String jobTitle;
    private String status;
}
