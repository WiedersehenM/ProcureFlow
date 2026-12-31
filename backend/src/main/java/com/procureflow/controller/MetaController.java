package com.procureflow.controller;

import com.procureflow.common.ApiResponse;
import com.procureflow.dto.meta.DepartmentView;
import com.procureflow.mapper.DepartmentMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/meta")
@RequiredArgsConstructor
public class MetaController {

    private final DepartmentMapper departmentMapper;

    @GetMapping("/departments")
    public ApiResponse<List<DepartmentView>> departments() {
        return ApiResponse.ok(departmentMapper.findAll().stream()
                .map(d -> new DepartmentView(d.getId(), d.getCode(), d.getName())).toList());
    }
}
