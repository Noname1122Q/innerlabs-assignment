package com.innerlabs.prompt_backend.repository;

import com.innerlabs.prompt_backend.entity.AiResponse;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AiResponseRepository extends JpaRepository<AiResponse, Long> {
    List<AiResponse> findByPromptIdOrderByCreatedAtDesc(Long promptId);
}

