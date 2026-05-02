package com.innerlabs.prompt_backend.repository;

import com.innerlabs.prompt_backend.entity.ErrorLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ErrorLogRepository extends JpaRepository<ErrorLog, Long> {
    List<ErrorLog> findByPromptIdOrderByCreatedAtDesc(Long promptId);
}
