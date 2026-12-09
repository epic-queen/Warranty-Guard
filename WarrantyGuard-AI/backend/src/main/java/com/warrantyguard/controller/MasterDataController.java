package com.warrantyguard.controller;

import com.warrantyguard.dto.Dtos.*;
import com.warrantyguard.entity.*;
import com.warrantyguard.exception.ApiException;
import com.warrantyguard.repository.*;
import com.warrantyguard.service.AuditService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Customers, products and warranties. Everyone logged in may read products (needed for the claim form); changes are limited to Admin/Claims Officer. */
@RestController
@RequiredArgsConstructor
public class MasterDataController {
    private static final String STAFF = "hasAnyRole('ADMIN','INVESTIGATOR','CLAIMS_OFFICER','MANAGER')";
    private static final String EDITOR = "hasAnyRole('ADMIN','CLAIMS_OFFICER')";

    private final CustomerRepository customers;
    private final ProductRepository products;
    private final WarrantyRepository warranties;
    private final AuditService audit;

    // ----- customers -----
    @PreAuthorize(STAFF) @GetMapping("/api/customers")
    public Page<Customer> customers(@RequestParam(defaultValue = "") String q, @PageableDefault(size = 20, sort = "id") Pageable p) {
        return customers.findByNameContainingIgnoreCaseOrEmailContainingIgnoreCase(q, q, p);
    }

    @PreAuthorize(EDITOR) @PostMapping("/api/customers") @ResponseStatus(HttpStatus.CREATED)
    public Customer createCustomer(@Valid @RequestBody CustomerDto d) { return saveCustomer(new Customer(), d); }

    @PreAuthorize(EDITOR) @PutMapping("/api/customers/{id}")
    public Customer updateCustomer(@PathVariable Long id, @Valid @RequestBody CustomerDto d) {
        return saveCustomer(customers.findById(id).orElseThrow(() -> ApiException.notFound("Customer not found")), d);
    }

    private Customer saveCustomer(Customer c, CustomerDto d) {
        c.setName(d.name().trim()); c.setEmail(d.email()); c.setPhone(d.phone()); c.setAddress(d.address());
        c.setCity(d.city()); c.setRegion(d.region()); c.setPostalCode(d.postalCode());
        customers.save(c);
        audit.log("CUSTOMER_SAVE", "Customer", c.getId(), c.getName());
        return c;
    }

    // ----- products -----
    @GetMapping("/api/products")
    public Page<Product> products(@RequestParam(defaultValue = "") String q, @PageableDefault(size = 200, sort = "name") Pageable p) {
        return products.findByNameContainingIgnoreCaseOrCategoryContainingIgnoreCase(q, q, p);
    }

    @PreAuthorize(EDITOR) @PostMapping("/api/products") @ResponseStatus(HttpStatus.CREATED)
    public Product createProduct(@Valid @RequestBody ProductDto d) { return saveProduct(new Product(), d); }

    @PreAuthorize(EDITOR) @PutMapping("/api/products/{id}")
    public Product updateProduct(@PathVariable Long id, @Valid @RequestBody ProductDto d) {
        return saveProduct(products.findById(id).orElseThrow(() -> ApiException.notFound("Product not found")), d);
    }

    private Product saveProduct(Product p, ProductDto d) {
        p.setName(d.name().trim()); p.setCategory(d.category().trim()); p.setBrand(d.brand()); p.setModel(d.model());
        products.save(p);
        audit.log("PRODUCT_SAVE", "Product", p.getId(), p.getName());
        return p;
    }

    // ----- warranties -----
    @PreAuthorize(STAFF) @GetMapping("/api/warranties")
    public Page<Warranty> warranties(@RequestParam(defaultValue = "") String q, @PageableDefault(size = 20, sort = "id") Pageable p) {
        return warranties.findBySerialNumberContainingIgnoreCase(q, p);
    }

    @PreAuthorize(EDITOR) @PostMapping("/api/warranties") @ResponseStatus(HttpStatus.CREATED)
    public Warranty createWarranty(@Valid @RequestBody WarrantyDto d) {
        if (warranties.existsBySerialNumberIgnoreCase(d.serialNumber().trim())) throw ApiException.conflict("This serial number already has a warranty record");
        return saveWarranty(new Warranty(), d);
    }

    @PreAuthorize(EDITOR) @PutMapping("/api/warranties/{id}")
    public Warranty updateWarranty(@PathVariable Long id, @Valid @RequestBody WarrantyDto d) {
        return saveWarranty(warranties.findById(id).orElseThrow(() -> ApiException.notFound("Warranty not found")), d);
    }

    private Warranty saveWarranty(Warranty w, WarrantyDto d) {
        if (d.endDate().isBefore(d.startDate())) throw ApiException.badRequest("End date must be after start date");
        w.setProduct(products.findById(d.productId()).orElseThrow(() -> ApiException.notFound("Product not found")));
        w.setCustomer(d.customerId() == null ? null : customers.findById(d.customerId()).orElseThrow(() -> ApiException.notFound("Customer not found")));
        w.setSerialNumber(d.serialNumber().trim()); w.setPurchaseDate(d.purchaseDate());
        w.setStartDate(d.startDate()); w.setEndDate(d.endDate()); w.setCoverageType(d.coverageType());
        warranties.save(w);
        audit.log("WARRANTY_SAVE", "Warranty", w.getId(), w.getSerialNumber());
        return w;
    }
}
