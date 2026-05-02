package com.innerlabs.prompt_backend.repository;

import com.innerlabs.prompt_backend.entity.Prompt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PromptRepository extends JpaRepository<Prompt, Long> {
    Optional<Prompt> findByPromptText(String promptText);
}
