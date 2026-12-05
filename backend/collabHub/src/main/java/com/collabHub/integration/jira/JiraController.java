package com.collabHub.integration.jira;

import com.collabHub.common.util.SecurityUtil;
import com.collabHub.integration.jira.dto.JiraProjectMappingRequest;
import com.collabHub.integration.jira.dto.JiraProjectMappingResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/integrations/jira")
@RequiredArgsConstructor
public class JiraController {

    private final JiraProjectMappingService mappingService;

    @PutMapping("/projects/{projectId}")
    public ResponseEntity<JiraProjectMappingResponse> setProjectMapping(
            @PathVariable Long projectId, @Valid @RequestBody JiraProjectMappingRequest request) {
        return ResponseEntity.ok(mappingService.setMapping(
                projectId, request, SecurityUtil.getCurrentUserEmail()));
    }

    @GetMapping("/projects/{projectId}")
    public ResponseEntity<JiraProjectMappingResponse> getProjectMapping(@PathVariable Long projectId) {
        return ResponseEntity.ok(mappingService.getMapping(projectId, SecurityUtil.getCurrentUserEmail()));
    }

    @DeleteMapping("/projects/{projectId}")
    public ResponseEntity<Void> deleteProjectMapping(@PathVariable Long projectId) {
        mappingService.deleteMapping(projectId, SecurityUtil.getCurrentUserEmail());
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }
}
