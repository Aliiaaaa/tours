package com.kettik.repository;

import com.kettik.entity.Customer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    Optional<Customer> findByPhone(String phone);

    Optional<Customer> findByTelegramChatId(Long chatId);

    Optional<Customer> findByGoogleSub(String googleSub);

    Optional<Customer> findByEmailIgnoreCase(String email);
}
