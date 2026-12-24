package com.meridian.hms;

import com.meridian.hms.config.DataSeeder;
import com.meridian.hms.domain.*;
import com.meridian.hms.domain.Enums.*;
import com.meridian.hms.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** The administrator is created first, as it is on the hosted site. */
@SpringBootTest(properties = {"spring.datasource.url=${TEST_DB_URL:jdbc:h2:mem:sample-data;DB_CLOSE_DELAY=-1}",
        "app.seed.enabled=true", "spring.jpa.hibernate.ddl-auto=create-drop",
        "APP_ADMIN_EMAIL=owner@example.com", "APP_ADMIN_PASSWORD=LongEnoughPassword1"})
class SampleDataTest {
    @Autowired DataSeeder seeder;
    @Autowired UserRepository users;
    @Autowired PatientRepository patients;
    @Autowired DoctorRepository doctors;
    @Autowired DoctorLeaveRepository leaves;
    @Autowired DepartmentRepository departments;
    @Autowired AppointmentRepository appointments;
    @Autowired MedicalRecordRepository records;
    @Autowired InvoiceRepository invoices;
    @Autowired MedicineRepository medicines;
    @Autowired StockBatchRepository batches;
    @Autowired StockMovementRepository movements;
    @Autowired LabTestRepository labTests;
    @Autowired LabOrderRepository labOrders;
    @Autowired BedRepository beds;
    @Autowired AdmissionRepository admissions;
    @Autowired FeedbackRepository feedback;

    @Test void sampleHospitalIsCompleteConsistentAndAddedOnce() {
        long people = users.count(), visits = appointments.count();
        seeder.run();
        assertThat(users.count()).isEqualTo(people);
        assertThat(appointments.count()).isEqualTo(visits);

        assertThat(departments.count()).isEqualTo(12);
        assertThat(doctors.count()).isEqualTo(26);
        assertThat(patients.count()).isEqualTo(120);
        assertThat(visits).isEqualTo(450L);
        assertThat(medicines.count()).isEqualTo(45);
        assertThat(labTests.count()).isEqualTo(24);
        assertThat(labOrders.count()).isEqualTo(120);
        assertThat(beds.count()).isEqualTo(72);
        assertThat(records.count()).isGreaterThan(180);
        assertThat(feedback.count()).isEqualTo(12);
        assertThat(users.findAll()).filteredOn(u -> "PENDING".equals(u.getApprovalStatus())).hasSize(4).noneMatch(User::isActive);
        assertThat(medicines.countLowStock()).isGreaterThan(0);

        assertThat(users.findByRoleOrderByNameAsc(Role.ADMIN)).singleElement()
                .satisfies(u -> assertThat(u.getEmail()).isEqualTo("owner@example.com"));
        assertThat(users.findAll()).filteredOn(u -> u.getRole() != Role.ADMIN)
                .allSatisfy(u -> {
                    assertThat(u.getPasswordHash()).isEqualTo(User.NO_PASSWORD);
                    assertThat(u.getEmail()).endsWith("@example.com");
                });

        LocalDateTime now = LocalDateTime.now().plusMinutes(1);
        List<Appointment> all = appointments.findAll();
        assertThat(all.stream().map(a -> a.getDoctor().getId() + "@" + a.getDateTime())).doesNotHaveDuplicates();
        for (AppointmentStatus status : AppointmentStatus.values()) {
            assertThat(all).anyMatch(a -> a.getStatus() == status);
        }
        assertThat(all).allSatisfy(a -> {
            assertThat(a.getCreatedAt()).isBefore(now);
            if (a.getStatus() == AppointmentStatus.BOOKED) assertThat(a.getDateTime()).isAfter(now.minusMinutes(5));
            else if (a.getStatus() != AppointmentStatus.CANCELLED) assertThat(a.getDateTime()).isBefore(now);
            assertThat(a.getDoctor().getAvailableSlots()).anyMatch(s -> s.getDayOfWeek() == a.getDateTime().getDayOfWeek().getValue()
                    && !a.getDateTime().toLocalTime().isBefore(s.getStartTime())
                    && !a.getDateTime().toLocalTime().plusMinutes(30).isAfter(s.getEndTime()));
        });
        for (DoctorLeave leave : leaves.findByStatusOrderByStartDateAsc(LeaveStatus.APPROVED)) {
            assertThat(all).noneMatch(a -> a.getDoctor().getId().equals(leave.getDoctor().getId())
                    && !a.getDateTime().toLocalDate().isBefore(leave.getStartDate())
                    && !a.getDateTime().toLocalDate().isAfter(leave.getEndDate()));
        }

        assertThat(invoices.findAll()).isNotEmpty().allSatisfy(i -> {
            BigDecimal paid = i.getPayments().stream().map(Invoice.Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
            assertThat(paid).isEqualByComparingTo(i.getAmountPaid());
            assertThat(i.getTotalAmount()).isEqualByComparingTo(i.getSubTotal().subtract(i.getDiscount()).add(i.getTaxAmount()));
            assertThat(i.getStatus()).isEqualTo(paid.signum() == 0 ? InvoiceStatus.PENDING
                    : paid.compareTo(i.getTotalAmount()) == 0 ? InvoiceStatus.PAID : InvoiceStatus.PARTIALLY_PAID);
        });
        assertThat(invoices.findAll().stream().map(Invoice::getStatus).collect(Collectors.toSet())).hasSize(3);

        for (Medicine medicine : medicines.findAll()) {
            int inBatches = batches.findAll().stream().filter(b -> b.getMedicine().getId().equals(medicine.getId())).mapToInt(StockBatch::getQuantity).sum();
            int moved = movements.findAll().stream().filter(m -> m.getMedicine().getId().equals(medicine.getId()))
                    .mapToInt(m -> m.getType() == StockMovementType.IN ? m.getQuantity() : -m.getQuantity()).sum();
            assertThat(medicine.getStockQuantity()).as(medicine.getName()).isEqualTo(inBatches).isEqualTo(moved).isNotNegative();
        }

        List<Admission> current = admissions.findByStatusOrderByAdmittedAtDesc(AdmissionStatus.ADMITTED);
        assertThat(current).hasSize((int) beds.countByStatus(BedStatus.OCCUPIED)).hasSize(44);
        assertThat(current.stream().map(a -> a.getPatient().getId())).doesNotHaveDuplicates();
        assertThat(current.stream().map(a -> a.getBed().getId())).doesNotHaveDuplicates();
        assertThat(current).allSatisfy(a -> assertThat(a.getAdmittedAt()).isBefore(now));
    }
}
