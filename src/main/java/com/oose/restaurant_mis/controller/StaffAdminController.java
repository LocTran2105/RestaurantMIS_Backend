package com.oose.restaurant_mis.controller;

import com.oose.restaurant_mis.dto.PageResponse;
import com.oose.restaurant_mis.entity.User;
import com.oose.restaurant_mis.enums.RoleType;
import com.oose.restaurant_mis.service.AuthService;
import com.oose.restaurant_mis.service.StaffService;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/admin/api/staff")
public class StaffAdminController {
    private static final Logger log = LoggerFactory.getLogger(StaffAdminController.class);

    @Autowired private StaffService staffService;

    @GetMapping
    @ResponseBody
    public PageResponse<User> list(@RequestParam(defaultValue = "0") int page,
                                   @RequestParam(defaultValue = "10") int size,
                                   @RequestParam(required = false) String keyword,
                                   @RequestParam(required = false) String role,
                                   @RequestParam(required = false) Boolean status) {
        return PageResponse.of(staffService.searchStaff(keyword, parseRole(role), status, page, size));
    }

    private RoleType parseRole(String role) {
        if (role == null || role.trim().isEmpty()) return null;
        try {
            return RoleType.valueOf(role);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @GetMapping("/content")
    public String getContent(@RequestParam(defaultValue = "0") int page,
                             @RequestParam(defaultValue = "10") int size,
                             @RequestParam(required = false) String keyword,
                             @RequestParam(required = false) String role,
                             Model model) {
        RoleType roleType = parseRole(role);
        Page<User> staffPage = staffService.searchStaff(keyword, roleType, null, page, size);

        model.addAttribute("staffPage", staffPage);
        model.addAttribute("currentPage", page);
        model.addAttribute("roles", RoleType.values());

        model.addAttribute("keyword", keyword);

        model.addAttribute("selectedRole", roleType);

        return "admin/staff :: content";
    }

    @PostMapping("/save")
    @ResponseBody
    public ResponseEntity<String> save(@ModelAttribute User user, HttpSession session) {
        User me = currentUser(session);
        return run("Dữ liệu bị trùng với một tài khoản khác!", () -> {
            User saved = staffService.save(user, me);
            // Tự sửa mình: cập nhật phiên, nếu không đổi mật khẩu xong sẽ bị đăng xuất
            if (saved.getUserId().equals(me.getUserId())) session.setAttribute(AuthService.SESSION_USER, saved);
        });
    }

    @PostMapping("/status/{id}")
    @ResponseBody
    public ResponseEntity<String> setStatus(@PathVariable Integer id, @RequestParam boolean active, HttpSession session) {
        return run("Không thể cập nhật tài khoản này!", () -> staffService.setActive(id, active, currentUser(session)));
    }

    @GetMapping("/edit/{id}")
    @ResponseBody
    public User edit(@PathVariable Integer id) {
        return staffService.getById(id);
    }

    @DeleteMapping("/delete/{id}")
    @ResponseBody
    public ResponseEntity<String> delete(@PathVariable Integer id, HttpSession session) {
        return run("Tài khoản này đã có dữ liệu liên quan nên không thể xóa. Hãy khóa tài khoản thay vì xóa!",
                () -> staffService.delete(id, currentUser(session)));
    }

    private static User currentUser(HttpSession session) {
        return (User) session.getAttribute(AuthService.SESSION_USER);
    }

    private static ResponseEntity<String> run(String conflictMessage, Runnable action) {
        try {
            action.run();
            return ResponseEntity.ok("success");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (DataIntegrityViolationException e) {
            return ResponseEntity.badRequest().body(conflictMessage);
        } catch (Exception e) {
            log.error("Lỗi quản lý tài khoản", e);
            return ResponseEntity.internalServerError().body("Đã xảy ra lỗi hệ thống!");
        }
    }
}
