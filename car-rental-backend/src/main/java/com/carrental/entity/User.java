package com.carrental.entity;

import jakarta.persistence.*;
import com.carrental.enums.States.*;

@Entity
@Table(name = "users")
public class User extends Timestamped {
    @Column(nullable = false) public String name;
    @Column(nullable = false, unique = true) public String email;
    @Column(nullable = false) public String passwordHash;
    @Enumerated(EnumType.STRING) public Role role = Role.CUSTOMER;
    @Enumerated(EnumType.STRING) public Account status = Account.ACTIVE;
}
