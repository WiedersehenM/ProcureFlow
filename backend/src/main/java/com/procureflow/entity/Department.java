package com.procureflow.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class Department {
    private Long id;
    private String code;
    private String name;
    private Long managerId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
