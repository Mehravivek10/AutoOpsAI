package com.autoops.controller;

import com.autoops.dto.AlertDTO;
import com.autoops.entity.AlertRuleEntity;
import com.autoops.security.AuthUtil;
import com.autoops.service.AlertRuleService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/api/alerts")
public class AlertController {
  private final AlertRuleService service;
  private final AuthUtil authUtil;
  public AlertController(AlertRuleService service, AuthUtil authUtil) { this.service=service; this.authUtil=authUtil; }

  @PostMapping
  public ResponseEntity<AlertRuleEntity> create(@RequestBody AlertDTO.CreateRequest request) {
    var user=authUtil.getCurrentUser().orElseThrow();
    return ResponseEntity.ok(service.create(request,user.getId()));
  }

  @GetMapping
  public ResponseEntity<java.util.List<AlertRuleEntity>> list() {
    var user=authUtil.getCurrentUser().orElseThrow();
    return ResponseEntity.ok(service.list(user.getId()));
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> delete(@PathVariable UUID id) {
    var user=authUtil.getCurrentUser().orElseThrow();
    service.delete(id,user.getId());
    return ResponseEntity.noContent().build();
  }
}

