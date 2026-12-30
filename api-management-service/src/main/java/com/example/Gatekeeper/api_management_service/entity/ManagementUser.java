package com.example.Gatekeeper.api_management_service.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;




@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "management_users")
public class ManagementUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY) 
    private Long id;
  
  

    @ManyToOne(fetch = jakarta.persistence.FetchType.LAZY)
    @JoinColumn(name = "organization_id")
    private Organization organization;

    @ManyToOne(fetch = jakarta.persistence.FetchType.EAGER)
    @JoinColumn(name = "role_id", nullable = false)
    private Role role; 

    private String username;
    private String passwordHash ; 
    private boolean enabled;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    // Getters and Setters
}