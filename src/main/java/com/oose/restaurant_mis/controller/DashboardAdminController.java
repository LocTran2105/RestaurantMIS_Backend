package com.oose.restaurant_mis.controller;

import com.oose.restaurant_mis.service.DashboardService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Controller
@RequestMapping("/admin/api/dashboard")
public class DashboardAdminController {

    @Autowired private DashboardService dashboardService;

    @GetMapping
    @ResponseBody
    public Map<String, Object> getDashboard(
            @RequestParam(required = false) String panelDate,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate) {
        return dashboardService.getDashboardData(panelDate, startDate, endDate);
    }

    @GetMapping("/content")
    public String getDashboardContent(
            @RequestParam(required = false) String panelDate,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            Model model) {

        model.addAllAttributes(dashboardService.getDashboardData(panelDate, startDate, endDate));
        return "admin/dashboard :: content";
    }
}