package com.example.Gatekeeper.api_management_service.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.Gatekeeper.api_management_service.entity.ManagementUser;

public interface ManagementUserRepository extends JpaRepository<ManagementUser, Long> {
    // Define methods for managing users in the repository

    Optional<ManagementUser> findByUsername(String username);

    Optional<ManagementUser> findByOrganizationId(Long organizationId);

    boolean existsByOrganizationId(Long organizationId);

    boolean existsByUsernameIgnoreCase(String username);
}


    