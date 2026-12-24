package com.meridian.hms.config;

import com.meridian.hms.config.DataSeeder.Case;
import com.meridian.hms.config.DataSeeder.Rx;
import com.meridian.hms.domain.*;
import com.meridian.hms.domain.Enums.*;
import com.meridian.hms.repository.*;
import com.meridian.hms.service.BillingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Extends the sample hospital back to a full year, once, and keeps today's clinic list filled.
 * It only touches sample doctors and patients, never the accounts of people who registered.
 */
@Component
@Order(20)
public class DemoHistory implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoHistory.class);
    private static final int VISITS = 380, TODAY = 14;

    private final UserRepository users;
    private final PatientRepository patients;
    private final DoctorRepository doctors;
    private final DoctorLeaveRepository leaves;
    private final AppointmentRepository appointments;
    private final MedicalRecordRepository records;
    private final PrescriptionRepository prescriptions;
    private final InvoiceRepository invoices;
    private final MedicineRepository medicines;
    private final StockMovementRepository movements;
    private final DispenseRepository dispenses;
    private final LabTestRepository labTests;
    private final LabOrderRepository labOrders;
    private final BedRepository beds;
    private final AdmissionRepository admissions;
    private final NotificationRepository notifications;
    private final AuditLogRepository audits;
    private final FeedbackRepository feedback;
    private final BillingService billing;
    private final boolean enabled;

    private Random random;
    private LocalDate today;
    private Map<String, Medicine> stock;
    private Map<String, LabTest> tests;
    /** What was dispensed each month, so that an equal delivery can be recorded. */
    private Map<YearMonth, Map<Medicine, Integer>> used;

    public DemoHistory(UserRepository users, PatientRepository patients, DoctorRepository doctors, DoctorLeaveRepository leaves,
                       AppointmentRepository appointments, MedicalRecordRepository records, PrescriptionRepository prescriptions,
                       InvoiceRepository invoices, MedicineRepository medicines, StockMovementRepository movements,
                       DispenseRepository dispenses, LabTestRepository labTests, LabOrderRepository labOrders, BedRepository beds,
                       AdmissionRepository admissions, NotificationRepository notifications, AuditLogRepository audits,
                       FeedbackRepository feedback, BillingService billing, @Value("${app.seed.enabled:false}") boolean enabled) {
        this.users = users;
        this.patients = patients;
        this.doctors = doctors;
        this.leaves = leaves;
        this.appointments = appointments;
        this.records = records;
        this.prescriptions = prescriptions;
        this.invoices = invoices;
        this.medicines = medicines;
        this.movements = movements;
        this.dispenses = dispenses;
        this.labTests = labTests;
        this.labOrders = labOrders;
        this.beds = beds;
        this.admissions = admissions;
        this.notifications = notifications;
        this.audits = audits;
        this.feedback = feedback;
        this.billing = billing;
        this.enabled = enabled;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (!enabled) {
            return;
        }
        List<Doctor> team = doctors.findAll().stream()
                .filter(d -> d.getLicenseNo() != null && d.getLicenseNo().matches("SAMPLE-\\d{4}") && d.getUser().getEmail().endsWith("@example.com"))
                .sorted(Comparator.comparing(Doctor::getLicenseNo)).toList();
        List<Patient> people = patients.findAll().stream()
                .filter(p -> p.getUser().getEmail().endsWith("@example.com") && p.getUser().getPhone() != null
                        && p.getUser().getPhone().startsWith("+94 70 000 "))
                .sorted(Comparator.comparing(Patient::getId)).toList();
        List<Appointment> existing = appointments.findAll();
        if (team.size() < 24 || people.size() < 100 || existing.isEmpty()) {
            return;
        }
        today = LocalDate.now();
        random = new Random(today.toEpochDay());
        used = new TreeMap<>();
        stock = new HashMap<>();
        medicines.findAll().forEach(m -> stock.put(m.getName(), m));
        tests = new HashMap<>();
        labTests.findAll().forEach(t -> tests.put(t.getCode(), t));

        LocalDate oldest = existing.stream().map(a -> a.getDateTime().toLocalDate()).min(Comparator.naturalOrder()).orElseThrow();
        if (oldest.isAfter(today.minusDays(200))) {
            addYear(team, people, today.minusDays(365), oldest.minusDays(1));
            log.info("Sample history extended back to {}: {} appointments in total.", today.minusDays(365), appointments.count());
        }
        fillToday(team, people, existing);
    }

    private record Plan(Doctor doctor, Patient patient, Case visit, LocalDateTime when) {
    }

    // ----------------------------------------------------------- the past year

    private void addYear(List<Doctor> team, List<Patient> people, LocalDate from, LocalDate to) {
        int days = (int) (to.toEpochDay() - from.toEpochDay()) + 1;
        for (int i = 0; i < people.size(); i++) {
            Patient p = people.get(i);
            LocalDateTime joined = from.minusDays(5 + i).atTime(10, 0);
            p.setCreatedAt(joined);
            p.getUser().setCreatedAt(joined);
        }
        team.forEach(d -> {
            d.setCreatedAt(from.minusDays(200).atTime(9, 0));
            d.getUser().setCreatedAt(d.getCreatedAt());
        });
        for (String email : List.of(DemoAccounts.RECEPTIONIST, DemoAccounts.PHARMACIST)) {
            users.findByEmailIgnoreCase(email).ifPresent(u -> u.setCreatedAt(from.minusDays(200).atTime(9, 0)));
        }

        List<DoctorLeave> away = new ArrayList<>();
        String[] reasons = {"Annual leave", "Medical conference in Colombo", "Family function in Kandy", "Training course", "Annual leave", "Personal matter"};
        for (int i = 0; i < reasons.length; i++) {
            LocalDate start = from.plusDays(20 + (long) i * (days - 40) / reasons.length);
            DoctorLeave leave = new DoctorLeave(team.get(i * 4 + 2), start, start.plusDays(1 + i % 3), reasons[i]);
            leave.setStatus(LeaveStatus.APPROVED);
            leave.setCreatedAt(start.minusDays(14).atTime(9, 0));
            away.add(leaves.save(leave));
        }

        Patient regular = find(people, DemoAccounts.PATIENT);
        Doctor physician = team.stream().filter(d -> d.getUser().getEmail().equals(DemoAccounts.DOCTOR)).findFirst().orElseThrow();
        List<Plan> plans = new ArrayList<>();
        Set<String> taken = new HashSet<>();
        for (int attempt = 0; attempt < 60000 && plans.size() < VISITS; attempt++) {
            // The demonstration patient and doctor come first, so that their own pages are full.
            Patient patient = plans.size() < 12 ? regular : people.get(random.nextInt(people.size()));
            Doctor doctor = plans.size() < 5 || plans.size() >= 12 && plans.size() < 90 ? physician : pick(team);
            plan(plans, taken, away, doctor, patient, from.plusDays(random.nextInt(days)), null);
        }
        plans.sort(Comparator.comparing(Plan::when));
        Map<String, Integer> tokens = new HashMap<>();
        for (Plan plan : plans) {
            int roll = random.nextInt(100);
            visit(plan, roll < 86 ? AppointmentStatus.COMPLETED : roll < 95 ? AppointmentStatus.CANCELLED : AppointmentStatus.NO_SHOW,
                    tokens.merge(plan.doctor().getId() + " " + plan.when().toLocalDate(), 1, Integer::sum), true);
        }

        used.forEach((month, amounts) -> amounts.forEach((medicine, quantity) -> {
            LocalDate first = month.atDay(1);
            movement(medicine, StockMovementType.IN, quantity, "Monthly delivery", "DELIVERY-" + month, "System",
                    (first.isBefore(from) ? from : first).atTime(7, 30));
        }));
        pastStays(people, regular, physician, from, days);
        inboxes(regular, physician);
    }

    private void pastStays(List<Patient> people, Patient regular, Doctor physician, LocalDate from, int days) {
        List<Bed> ward = beds.findAll().stream().filter(b -> b.getCode().startsWith("MED-")).sorted(Comparator.comparing(Bed::getCode)).toList();
        List<Patient> adults = people.stream().filter(p -> p.getAge() >= 18 && p != regular).toList();
        String[][] causes = {{"Dengue fever", "Platelets recovered. Discharged in good health."}, {"Chest infection", "Recovered well on antibiotics."},
                {"High blood sugar", "Sugar controlled. Diabetes clinic booked."}, {"Severe gastroenteritis", "Fluids given. Eating normally."}};
        for (int i = 0; i < 24; i++) {
            int nights = 2 + i % 4;
            LocalDate in = from.plusDays(3 + (long) i * (days - 12) / 24);
            Admission stay = new Admission(i == 14 ? regular : adults.get(i * 3 % adults.size()), physician, ward.get(i % ward.size()),
                    causes[i % 4][0], causes[i % 4][1]);
            stay.setAdmittedAt(in.atTime(11, 0));
            stay.setDischargedAt(in.plusDays(nights).atTime(10, 0));
            stay.setStatus(AdmissionStatus.DISCHARGED);
            stay.setCreatedAt(stay.getAdmittedAt());
            stay = admissions.save(stay);
            Invoice invoice = new Invoice();
            invoice.setAdmission(stay);
            invoice.setNotes("Discharge invoice for admission #" + stay.getId());
            item(invoice, "Room charge - " + stay.getBed().getWard().getName() + " / " + stay.getBed().getCode() + " (" + nights + " nights)",
                    nights, stay.getDailyCharge());
            item(invoice, "In-patient care - " + physician.getUser().getName(), 1, physician.getConsultationFee());
            bill(invoice, stay.getPatient(), "9" + String.format("%04d", stay.getId()), stay.getDischargedAt(), 1.0);
        }
    }

    private void inboxes(Patient regular, Doctor physician) {
        LocalDateTime now = LocalDateTime.now();
        User doctor = physician.getUser();
        notify(doctor, "Leave approved", "Your leave request was approved.", NotificationType.SYSTEM, "/doctor/availability", now.minusDays(9));
        notify(doctor, "Lab results ready", "New results are available for your patients.", NotificationType.LAB, "/doctor/lab", now.minusDays(1));
        notify(doctor, "New bookings", "Patients have booked visits with you this week.", NotificationType.APPOINTMENT, "/doctor/appointments", now.minusHours(2));
        users.findByEmailIgnoreCase(DemoAccounts.PHARMACIST).ifPresent(u -> {
            notify(u, "Low stock", medicines.countLowStock() + " medicines are at or below their reorder level.", NotificationType.PHARMACY, "/pharmacist", now.minusHours(3));
            notify(u, "Prescriptions waiting", "Doctors have issued prescriptions that are ready to dispense.", NotificationType.PHARMACY, "/pharmacist", now.minusHours(1));
        });
        users.findByEmailIgnoreCase(DemoAccounts.RECEPTIONIST).ifPresent(u -> {
            notify(u, "Today's clinic list", "Patients are booked for today. Check them in when they arrive.", NotificationType.APPOINTMENT, "/receptionist/appointments", now.minusHours(2));
            notify(u, "Payments to collect", "Some invoices still have a balance.", NotificationType.BILLING, "/receptionist/billing", now.minusDays(1));
        });
        String[][] requests = {{"SUGGESTION", "Reminder before my visit", "A reminder the evening before would help me.", "RESOLVED"},
                {"BILLING", "Question about my invoice", "Can I pay the balance at the front desk?", "OPEN"}};
        for (int i = 0; i < requests.length; i++) {
            Feedback f = new Feedback();
            f.setUser(regular.getUser());
            f.setCategory(FeedbackCategory.valueOf(requests[i][0]));
            f.setSubject(requests[i][1]);
            f.setMessage(requests[i][2]);
            f.setStatus(FeedbackStatus.valueOf(requests[i][3]));
            f.setCreatedAt(now.minusDays(40 - 38L * i));
            f.setUpdatedAt(f.getCreatedAt());
            feedback.save(f);
        }
    }

    // ------------------------------------------------------------------- today

    /** The seed only fills its own first day, so later days would look empty at the front desk. */
    private void fillToday(List<Doctor> team, List<Patient> people, List<Appointment> existing) {
        LocalDateTime start = today.atStartOfDay(), end = today.plusDays(1).atStartOfDay();
        List<Appointment> list = existing.stream().filter(a -> !a.getDateTime().isBefore(start) && a.getDateTime().isBefore(end)).toList();
        Set<Long> sample = new HashSet<>();
        team.forEach(d -> sample.add(d.getId()));
        int missing = TODAY - (int) list.stream().filter(a -> sample.contains(a.getDoctor().getId())).count();
        if (missing <= 0) {
            return;
        }
        Set<String> taken = new HashSet<>();
        Map<String, Integer> tokens = new HashMap<>();
        for (Appointment a : list) {
            taken.add("doctor " + a.getDoctor().getId() + " " + a.getDateTime());
            taken.add("patient " + a.getPatient().getId() + " " + today);
            tokens.merge(a.getDoctor().getId() + " " + today, a.getTokenNumber() == null ? 1 : a.getTokenNumber(), Math::max);
        }
        Set<Long> inWard = new HashSet<>();
        admissions.findByStatusOrderByAdmittedAtDesc(AdmissionStatus.ADMITTED).forEach(a -> inWard.add(a.getPatient().getId()));
        List<Patient> free = people.stream().filter(p -> !inWard.contains(p.getId())).toList();
        List<DoctorLeave> away = leaves.findByStatusOrderByStartDateAsc(LeaveStatus.APPROVED);
        Doctor physician = team.stream().filter(d -> d.getUser().getEmail().equals(DemoAccounts.DOCTOR)).findFirst().orElseThrow();
        LocalDateTime now = LocalDateTime.now();
        List<Plan> plans = new ArrayList<>();
        for (int attempt = 0; attempt < 8000 && plans.size() < missing; attempt++) {
            Doctor doctor = plans.size() < 4 && attempt < 1000 ? physician : pick(team);
            // Later slots first, so the desk still has people to check in.
            plan(plans, taken, away, doctor, pick(free), today, attempt < 4000 ? now : null);
        }
        plans.sort(Comparator.comparing(Plan::when));
        for (Plan plan : plans) {
            visit(plan, plan.when().isAfter(now) ? AppointmentStatus.BOOKED : AppointmentStatus.COMPLETED,
                    tokens.merge(plan.doctor().getId() + " " + today, 1, Integer::sum), false);
        }
    }

    // ----------------------------------------------------------------- a visit

    /** Adds the visit only if the doctor works then and nobody is booked twice. */
    private void plan(List<Plan> plans, Set<String> taken, List<DoctorLeave> away, Doctor doctor, Patient patient, LocalDate day, LocalDateTime after) {
        DoctorAvailability window = doctor.getAvailableSlots().stream().filter(s -> s.getDayOfWeek() == day.getDayOfWeek().getValue()).findFirst().orElse(null);
        List<Case> cases = DataSeeder.CASES.stream().filter(c -> c.department().equals(doctor.getDepartment().getName()) && c.fits(patient)).toList();
        if (window == null || cases.isEmpty() || away.stream().anyMatch(l -> l.getDoctor().getId().equals(doctor.getId())
                && !day.isBefore(l.getStartDate()) && !day.isAfter(l.getEndDate()))) {
            return;
        }
        int slots = (int) (Duration.between(window.getStartTime(), window.getEndTime()).toMinutes() / 30);
        LocalDateTime when = day.atTime(window.getStartTime()).plusMinutes(30L * random.nextInt(slots));
        String patientDay = "patient " + patient.getId() + " " + day;
        if (after != null && !when.isAfter(after) || taken.contains(patientDay) || !taken.add("doctor " + doctor.getId() + " " + when)) {
            return;
        }
        taken.add(patientDay);
        plans.add(new Plan(doctor, patient, pick(cases), when));
    }

    private void visit(Plan plan, AppointmentStatus status, int token, boolean past) {
        LocalDateTime when = plan.when();
        Appointment a = new Appointment(plan.patient(), plan.doctor(), when, 30, plan.visit().reason());
        a.setStatus(status);
        a.setFee(plan.doctor().getConsultationFee());
        a.setTokenNumber(token);
        a.setCreatedAt(when.minusDays(2 + random.nextInt(5)));
        a.setUpdatedAt(status == AppointmentStatus.BOOKED ? a.getCreatedAt() : earlier(when.plusMinutes(25)));
        if (status == AppointmentStatus.CANCELLED) {
            a.setNotes("Cancelled at the patient's request.");
        }
        if (status == AppointmentStatus.COMPLETED) {
            a.setCheckedInAt(when.minusMinutes(10));
            a.setNotes("Visit completed.");
        }
        a = appointments.save(a);
        if (past ? random.nextInt(4) == 0 : status == AppointmentStatus.BOOKED) {
            audit("Gayani Kodikara", "RECEPTIONIST", "RECEPTION_BOOK_APPOINTMENT", "Appointment", a.getId(), a.getCreatedAt());
        }
        if (status != AppointmentStatus.COMPLETED) {
            return;
        }

        Invoice invoice = new Invoice();
        invoice.setAppointment(a);
        invoice.setNotes("Consultation invoice for the visit on " + when.format(DateTimeFormatter.ofPattern("d MMM yyyy HH:mm")));
        item(invoice, "Consultation - " + plan.doctor().getUser().getName() + " (" + plan.doctor().getDepartment().getName() + ")", 1, a.getFee());
        bill(invoice, plan.patient(), String.format("%05d", a.getId()), earlier(when.plusMinutes(30)),
                past ? (random.nextInt(100) < 95 ? 1.0 : 0.5) : pick(List.of(1.0, 0.5, 0.0)));

        LocalDateTime written = earlier(when.plusMinutes(20));
        MedicalRecord record = records.save(DataSeeder.record(a, plan.visit(), written, random));
        Prescription prescription = new Prescription();
        prescription.setMedicalRecord(record);
        prescription.setPatient(plan.patient());
        prescription.setDoctor(plan.doctor());
        prescription.setAdvice(plan.visit().advice());
        prescription.setCreatedAt(written);
        for (Rx rx : plan.visit().medicines()) {
            Prescription.PrescriptionItem line = new Prescription.PrescriptionItem();
            line.setMedicineName(rx.medicine());
            line.setDosage(rx.dosage());
            line.setFrequency(rx.frequency());
            line.setDurationDays(rx.days());
            line.setQuantity(rx.quantity());
            line.setInstructions(rx.instructions());
            prescription.getItems().add(line);
        }
        prescription = prescriptions.save(prescription);
        record.setPrescription(prescription);
        if (past) {
            dispense(prescription, written.plusMinutes(30));
        }
        for (String code : plan.visit().tests()) {
            if (!past || random.nextInt(100) < 45 || plan.patient().getUser().getEmail().equals(DemoAccounts.PATIENT)) {
                lab(a, tests.get(code), written, past);
            }
        }
    }

    /** Today's stock is already counted, so each past sale is matched by a delivery instead of taken from a batch. */
    private void dispense(Prescription prescription, LocalDateTime when) {
        Dispense dispense = new Dispense();
        dispense.setPrescription(prescription);
        dispense.setPatient(prescription.getPatient());
        dispense.setDispensedBy("Shehan Mendis");
        dispense.setCreatedAt(when);
        BigDecimal total = BigDecimal.ZERO;
        for (Prescription.PrescriptionItem line : prescription.getItems()) {
            Medicine medicine = stock.get(line.getMedicineName());
            if (medicine == null) {
                return;
            }
            BigDecimal amount = medicine.getPrice().multiply(BigDecimal.valueOf(line.getQuantity()));
            total = total.add(amount);
            dispense.getItems().add(new Dispense.DispenseItem(medicine.getName(), line.getQuantity(), medicine.getPrice(), amount));
        }
        dispense.setTotalAmount(total);
        dispense = dispenses.save(dispense);
        for (Prescription.PrescriptionItem line : prescription.getItems()) {
            Medicine medicine = stock.get(line.getMedicineName());
            movement(medicine, StockMovementType.OUT, line.getQuantity(), "Dispensed", "RX-" + prescription.getId(), "Shehan Mendis", when);
            used.computeIfAbsent(YearMonth.from(when), m -> new LinkedHashMap<>()).merge(medicine, line.getQuantity(), Integer::sum);
        }
        if (random.nextInt(4) == 0) {
            audit("Shehan Mendis", "PHARMACIST", "DISPENSE_PRESCRIPTION", "Dispense", dispense.getId(), when);
        }
    }

    private void lab(Appointment a, LabTest test, LocalDateTime ordered, boolean done) {
        if (test == null) {
            return;
        }
        LabOrder order = new LabOrder(a.getPatient(), a.getDoctor(), test, test.getCode().equals("DENGUE") ? LabPriority.URGENT : LabPriority.ROUTINE);
        order.setAppointment(a);
        order.setOrderedAt(ordered);
        order.setCreatedAt(ordered);
        order.setReferenceRange(test.getReferenceRange());
        order.setStatus(done ? LabOrderStatus.COMPLETED : LabOrderStatus.ORDERED);
        if (done) {
            order.setCollectedAt(ordered.plusMinutes(40));
            order.setTechnician("Ruwani Costa");
            order.setCompletedAt(order.getCollectedAt().plusHours(test.getTurnaroundHours()));
            order.setResultValue(pick(Arrays.asList(DataSeeder.RESULTS.get(test.getCode()))));
            order.setResultUnit(test.getUnit());
            order.setRemarks("Reviewed and released.");
        }
        labOrders.save(order);
    }

    // ----------------------------------------------------------------- helpers

    private static void item(Invoice invoice, String description, int quantity, BigDecimal price) {
        BigDecimal unit = price.setScale(2, RoundingMode.HALF_UP);
        invoice.getItems().add(new Invoice.InvoiceItem(description, quantity, unit, unit.multiply(BigDecimal.valueOf(quantity))));
    }

    /** Five digits after the date, so these numbers can never match the four-digit ones used for real invoices. */
    private void bill(Invoice invoice, Patient patient, String number, LocalDateTime raised, double share) {
        invoice.setPatient(patient);
        invoice.setInvoiceNumber("INV-" + raised.format(DateTimeFormatter.BASIC_ISO_DATE) + "-" + number);
        invoice.setCreatedAt(raised);
        invoice.setDueDate(raised.toLocalDate().plusDays(14));
        billing.recalculate(invoice);
        if (share > 0) {
            BigDecimal amount = invoice.getTotalAmount().multiply(BigDecimal.valueOf(share)).setScale(2, RoundingMode.HALF_UP);
            invoice.getPayments().add(new Invoice.Payment(amount, pick(List.of(PaymentMethod.CASH, PaymentMethod.CARD, PaymentMethod.BANK_TRANSFER)),
                    "SAMPLE-" + number, earlier(raised.plusMinutes(25)), "Gayani Kodikara"));
            invoice.setAmountPaid(amount);
            invoice.setStatus(billing.deriveStatus(invoice.getTotalAmount(), amount));
        }
        invoices.save(invoice);
    }

    private void movement(Medicine medicine, StockMovementType type, int quantity, String reason, String reference, String actor, LocalDateTime when) {
        StockMovement movement = new StockMovement(medicine, type, quantity, reason, reference, actor);
        movement.setCreatedAt(when);
        movements.save(movement);
    }

    private void notify(User user, String title, String message, NotificationType type, String link, LocalDateTime when) {
        Notification notification = new Notification(user, title, message, type, link);
        notification.setCreatedAt(when);
        notifications.save(notification);
    }

    private void audit(String actor, String role, String action, String entity, Long id, LocalDateTime when) {
        AuditLog entry = new AuditLog(actor, role, action, entity, String.valueOf(id), "Sample data", "127.0.0.1");
        entry.setCreatedAt(when);
        audits.save(entry);
    }

    private static Patient find(List<Patient> people, String email) {
        return people.stream().filter(p -> p.getUser().getEmail().equals(email)).findFirst().orElseThrow();
    }

    private static LocalDateTime earlier(LocalDateTime when) {
        LocalDateTime now = LocalDateTime.now();
        return when.isAfter(now) ? now : when;
    }

    private <T> T pick(List<T> options) {
        return options.get(random.nextInt(options.size()));
    }
}
