package com.nitj.billing.service;

import com.nitj.billing.dto.CustomerCreateRequest;
import com.nitj.billing.exception.BadRequestException;
import com.nitj.billing.exception.ConflictException;
import com.nitj.billing.exception.NotFoundException;
import com.nitj.billing.model.Customer;
import com.nitj.billing.model.Tenant;
import com.nitj.billing.repository.CustomerRepository;
import com.nitj.billing.repository.TenantRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CustomerService {
    @Autowired
    private CustomerRepository customerRepository;
    @Autowired
    private TenantRepository tenantRepository;

    public Customer createCustomer(Long tenantId, CustomerCreateRequest request) {
        if (request == null || isBlank(request.name()) || isBlank(request.email())) {
            throw new BadRequestException("Customer name and email are required.");
        }
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new NotFoundException("Cannot register customer. Tenant with ID " + tenantId + " not found."));
        String email = request.email().trim();
        if (customerRepository.existsByEmailIgnoreCaseAndTenantId(email, tenantId)) {
            throw new ConflictException("A customer with email '" + email + "' is already registered under this business!");
        }
        Customer customer = new Customer();
        customer.setName(request.name().trim());
        customer.setEmail(email);
        customer.setTenant(tenant);
         try {
            return customerRepository.saveAndFlush(customer);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("A customer with email '" + email + "' is already registered under this business!");
        }
    }

    public List<Customer> getCustomersByTenant(Long tenantId) {
        return customerRepository.findByTenantId(tenantId);
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}