package com.warrantyguard.service;

import com.warrantyguard.config.AppProperties;
import com.warrantyguard.dto.Dtos.ClaimRequest;
import com.warrantyguard.entity.*;
import com.warrantyguard.entity.Enums.Role;
import com.warrantyguard.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * First-run bootstrap: creates one account per role and (optionally) clearly-labelled DEMO data so every screen has content.
 * Disable in production with SEED_ENABLED=false (or SEED_DEMO_DATA=false to keep only the accounts).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {
    private final UserRepository users;
    private final CustomerRepository customers;
    private final ProductRepository products;
    private final WarrantyRepository warranties;
    private final PasswordEncoder encoder;
    private final ClaimService claimService;
    private final AppProperties props;

    @Override
    public void run(String... args) {
        if (!props.getSeed().isEnabled() || users.count() > 0) return;
        User admin = user("Admin User", "admin@warrantyguard.local", Role.ADMIN, null);
        user("Ivy Investigator", "investigator@warrantyguard.local", Role.INVESTIGATOR, null);
        user("Ian Investigator", "investigator2@warrantyguard.local", Role.INVESTIGATOR, null);
        user("Olivia Officer", "officer@warrantyguard.local", Role.CLAIMS_OFFICER, null);
        user("Max Manager", "manager@warrantyguard.local", Role.MANAGER, null);
        log.info("Seeded staff accounts (password from SEED_PASSWORD). Change them before going live.");
        if (!props.getSeed().isDemoData()) return;

        Customer asha = customer("Asha Menon", "asha@example.com", "9000000001", "12 Lake Road", "Chennai", "Tamil Nadu", "600001");
        Customer ravi = customer("Ravi Kumar", "ravi@example.com", "9000000002", "44 Park Street", "Bengaluru", "Karnataka", "560001");
        Customer meera = customer("Meera Iyer", "meera@example.com", "9000000003", "44 Park Street", "Bengaluru", "Karnataka", "560001");   // same address as Ravi on purpose (shared-contact demo)
        user("Asha Menon", "customer@warrantyguard.local", Role.CUSTOMER, asha);

        Product laptop = product("ProBook 14 Laptop", "Laptops", "Acme", "PB14");
        Product phone = product("Nova X Smartphone", "Phones", "Acme", "NX1");
        Product fridge = product("CoolMax Refrigerator", "Appliances", "Acme", "CM300");

        LocalDate today = LocalDate.now();
        warranty(laptop, asha, "LT-ASH-1001", today.minusMonths(8), 12);
        warranty(laptop, asha, "LT-ASH-2002", today.minusMonths(30), 24);   // already expired
        warranty(phone, ravi, "PH-RAV-3001", today.minusMonths(5), 12);
        warranty(phone, ravi, "PH-RAV-3002", today.minusMonths(4), 12);
        warranty(phone, ravi, "PH-RAV-3003", today.minusMonths(3), 12);
        warranty(fridge, meera, "FR-MEE-4001", today.minusMonths(10), 24);

        // Normal claim, expired-warranty claim, repeated serial, three claims by one customer, and an impossible date order
        // claim(actor, customer, serial, purchase, claimDaysAgo, damageDaysBeforeClaim, description, amount, serviceCenter)
        claim(admin, asha, "LT-ASH-1001", today.minusMonths(8), 40, 5, "Battery drains in 20 minutes", 120, "TechFix Chennai");
        claim(admin, asha, "LT-ASH-2002", today.minusMonths(30), 20, 2, "Screen flickering", 300, "TechFix Chennai");
        claim(admin, asha, "LT-ASH-1001", today.minusMonths(8), 10, 1, "Battery drains in 20 minutes again", 130, "TechFix Chennai");
        claim(admin, ravi, "PH-RAV-3001", today.minusMonths(5), 60, 2, "Cracked display", 90, "Mobile Care BLR");
        claim(admin, ravi, "PH-RAV-3002", today.minusMonths(4), 45, 1, "Charging port loose", 60, "Mobile Care BLR");
        claim(admin, ravi, "PH-RAV-3003", today.minusMonths(3), 12, 1, "Speaker not working", 70, "Mobile Care BLR");
        claim(admin, meera, "FR-MEE-4001", today.minusMonths(10), 5, 330, "Not cooling", 400, "Cool Service BLR");   // damage 330 days before claim = before purchase
        log.info("Seeded DEMO customers, products, warranties and claims.");
    }

    private User user(String name, String email, Role role, Customer c) {
        User u = new User();
        u.setFullName(name); u.setEmail(email); u.setRole(role); u.setCustomer(c);
        u.setPasswordHash(encoder.encode(props.getSeed().getPassword()));
        return users.save(u);
    }

    private Customer customer(String n, String e, String ph, String addr, String city, String region, String pc) {
        Customer c = new Customer();
        c.setName(n); c.setEmail(e); c.setPhone(ph); c.setAddress(addr); c.setCity(city); c.setRegion(region); c.setPostalCode(pc);
        return customers.save(c);
    }

    private Product product(String n, String cat, String brand, String model) {
        Product p = new Product();
        p.setName(n); p.setCategory(cat); p.setBrand(brand); p.setModel(model);
        return products.save(p);
    }

    private void warranty(Product p, Customer c, String serial, LocalDate purchase, int months) {
        Warranty w = new Warranty();
        w.setProduct(p); w.setCustomer(c); w.setSerialNumber(serial); w.setPurchaseDate(purchase);
        w.setStartDate(purchase); w.setEndDate(purchase.plusMonths(months)); w.setCoverageType("Standard manufacturer warranty");
        warranties.save(w);
    }

    private void claim(User actor, Customer c, String serial, LocalDate purchase, int claimDaysAgo, int damageDaysBefore, String desc, int amount, String sc) {
        LocalDate claimDate = LocalDate.now().minusDays(claimDaysAgo);
        claimService.create(new ClaimRequest(c.getId(), serial, null, purchase, claimDate.minusDays(damageDaysBefore), desc, null, BigDecimal.valueOf(amount), sc, claimDate), actor);
    }
}
