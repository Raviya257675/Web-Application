package com.meridian.hms.config;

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
 * Fills an empty hospital with sample data when APP_SEED_ENABLED=true.
 *
 * Everyone here is invented. Addresses use example.com, which can never receive mail, and no
 * sample account has a password, so none of them can sign in. No administrator is created.
 * The random seed is fixed, and dates are relative to today.
 */
@Component
@Order(10)
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepository users;
    private final PatientRepository patients;
    private final DepartmentRepository departments;
    private final DoctorRepository doctors;
    private final DoctorLeaveRepository leaves;
    private final AppointmentRepository appointments;
    private final MedicalRecordRepository records;
    private final PrescriptionRepository prescriptions;
    private final InvoiceRepository invoices;
    private final MedicineRepository medicines;
    private final StockBatchRepository batches;
    private final StockMovementRepository movements;
    private final DispenseRepository dispenses;
    private final LabTestRepository labTests;
    private final LabOrderRepository labOrders;
    private final WardRepository wards;
    private final BedRepository beds;
    private final AdmissionRepository admissions;
    private final NotificationRepository notifications;
    private final AuditLogRepository audits;
    private final BillingService billing;
    private final boolean enabled;

    private Random random;
    private LocalDate today;
    private int invoiceCounter;

    public DataSeeder(UserRepository users, PatientRepository patients, DepartmentRepository departments,
                      DoctorRepository doctors, DoctorLeaveRepository leaves, AppointmentRepository appointments,
                      MedicalRecordRepository records, PrescriptionRepository prescriptions, InvoiceRepository invoices,
                      MedicineRepository medicines, StockBatchRepository batches, StockMovementRepository movements,
                      DispenseRepository dispenses, LabTestRepository labTests, LabOrderRepository labOrders,
                      WardRepository wards, BedRepository beds, AdmissionRepository admissions,
                      NotificationRepository notifications, AuditLogRepository audits, BillingService billing,
                      @Value("${app.seed.enabled:false}") boolean enabled) {
        this.users = users;
        this.patients = patients;
        this.departments = departments;
        this.doctors = doctors;
        this.leaves = leaves;
        this.appointments = appointments;
        this.records = records;
        this.prescriptions = prescriptions;
        this.invoices = invoices;
        this.medicines = medicines;
        this.batches = batches;
        this.movements = movements;
        this.dispenses = dispenses;
        this.labTests = labTests;
        this.labOrders = labOrders;
        this.wards = wards;
        this.beds = beds;
        this.admissions = admissions;
        this.notifications = notifications;
        this.audits = audits;
        this.billing = billing;
        this.enabled = enabled;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (!enabled) {
            return;
        }
        if (departments.count() > 0) {
            log.info("Sample data was not added because the hospital already has departments.");
            return;
        }
        random = new Random(2026);
        today = LocalDate.now();
        invoiceCounter = 0;
        seed();
        log.info("Sample data added: {} doctors, {} patients, {} appointments, {} invoices.",
                doctors.count(), patients.count(), appointments.count(), invoices.count());
    }

    // ------------------------------------------------------------------ people

    private record PersonSpec(String name, Gender gender, int age, String town, String blood, String allergy) {
    }

    /** A reason to visit, with a diagnosis and treatment that belong together. */
    private record Case(String department, String reason, String diagnosis, String symptoms, String advice,
                        int minAge, int maxAge, Gender gender, List<Rx> medicines, List<String> tests) {
        boolean fits(Patient p) {
            return p.getAge() >= minAge && p.getAge() <= maxAge && (gender == null || gender == p.getGender());
        }
    }

    private record Rx(String medicine, String dosage, String frequency, int days, int quantity, String instructions) {
    }

    private static PersonSpec m(String name, int age, String town, String blood, String allergy) {
        return new PersonSpec(name, Gender.MALE, age, town, blood, allergy);
    }

    private static PersonSpec f(String name, int age, String town, String blood, String allergy) {
        return new PersonSpec(name, Gender.FEMALE, age, town, blood, allergy);
    }

    private static final List<PersonSpec> PATIENTS = List.of(
            f("Sanduni Perera", 29, "Colombo", "O+", "None"), m("Kasun Bandara", 41, "Kandy", "B+", "Penicillin"),
            f("Ishara Dissanayake", 34, "Kurunegala", "A+", "None"), f("Priyanka Nadarajah", 38, "Jaffna", "O+", "None"),
            m("Mohamed Irfan", 52, "Batticaloa", "B+", "Sulfa drugs"), f("Chamari Herath", 47, "Matara", "AB+", "None"),
            m("Tharindu Senanayake", 25, "Negombo", "O-", "None"), f("Kavitha Sivapalan", 31, "Jaffna", "A+", "Latex"),
            m("Nuwan Karunaratne", 58, "Galle", "O+", "None"), f("Zainab Farook", 27, "Colombo", "B-", "None"),
            m("Dinesh Kumarasinghe", 63, "Anuradhapura", "A-", "None"), f("Rochelle Jansz", 44, "Colombo", "O+", "Shellfish"),
            m("Ruwan Abeysekara", 36, "Badulla", "B+", "None"), f("Malini Weerasinghe", 69, "Kandy", "O+", "Penicillin"),
            m("Suresh Balasubramaniam", 49, "Batticaloa", "A+", "None"), f("Hiruni Gamage", 22, "Galle", "AB-", "None"),
            m("Ajith Ranasinghe", 71, "Kurunegala", "B+", "None"), f("Nimali Fonseka", 55, "Negombo", "O+", "None"),
            m("Rizwan Cassim", 33, "Colombo", "A+", "None"), f("Deepika Samarasinghe", 30, "Matara", "B+", "None"),
            m("Lahiru Wijesinghe", 28, "Kandy", "O+", "None"), f("Anoma Liyanage", 61, "Badulla", "A+", "Aspirin"),
            m("Ganesh Thiruchelvam", 45, "Jaffna", "O-", "None"), f("Shanika Edirisinghe", 26, "Anuradhapura", "O+", "None"),
            m("Bandula Rajapaksha", 66, "Matara", "B+", "None"), f("Nadia Hameed", 39, "Batticaloa", "AB+", "None"),
            m("Chathura Peiris", 37, "Negombo", "A+", "None"), f("Yamuna Ekanayake", 50, "Kurunegala", "O+", "None"),
            m("Trevor Van Dort", 57, "Colombo", "A-", "None"), f("Oshadi Jayasuriya", 24, "Galle", "B+", "None"),
            m("Senuth Alwis", 7, "Colombo", "O+", "None"), f("Amaya Wickremaratne", 5, "Kandy", "A+", "None"),
            m("Kavin Ratnasingham", 9, "Jaffna", "B+", "Peanuts"), f("Dinuli Hettiarachchi", 3, "Matara", "O+", "None"),
            m("Yusuf Nazeer", 11, "Batticaloa", "A+", "None"), f("Sithumi Madushani", 8, "Kurunegala", "O-", "None"),
            m("Thevindu Gunawardena", 4, "Negombo", "AB+", "None"), f("Maya Selvarajah", 12, "Jaffna", "B+", "None"),
            m("Isuru Pathirana", 19, "Badulla", "O+", "None"), f("Leela Mahendran", 73, "Colombo", "A+", "None"));

    private static Rx rx(String medicine, String dosage, String frequency, int days, int quantity, String instructions) {
        return new Rx(medicine, dosage, frequency, days, quantity, instructions);
    }

    private static final List<Case> CASES = List.of(
            new Case("Cardiology", "High blood pressure review", "Essential hypertension", "Occasional headache, high home readings",
                    "Reduce salt and walk for 30 minutes a day.", 40, 90, null,
                    List.of(rx("Amlodipine 5mg", "5 mg", "Once daily", 30, 30, "In the morning"), rx("Losartan 50mg", "50 mg", "Once daily", 30, 30, "In the morning")), List.of("LIPID", "CREAT", "ECG")),
            new Case("Cardiology", "Chest tightness when climbing stairs", "Stable angina", "Chest tightness on effort, relieved by rest",
                    "Stop and rest if pain starts. Go to emergency care if it lasts over 10 minutes.", 45, 90, null,
                    List.of(rx("Atorvastatin 20mg", "20 mg", "Once at night", 30, 30, "After dinner"), rx("Bisoprolol 2.5mg", "2.5 mg", "Once daily", 30, 30, "In the morning")), List.of("ECG", "LIPID")),
            new Case("General Medicine", "Fever and body aches", "Viral fever", "Fever for two days, body aches, no bleeding",
                    "Drink plenty of fluids. Return if the fever passes three days or if any bleeding occurs.", 16, 90, null,
                    List.of(rx("Paracetamol 500mg", "1 g", "Every 6 hours as needed", 3, 24, "No more than 8 tablets a day")), List.of("FBC", "DENGUE")),
            new Case("General Medicine", "Diabetes follow-up", "Type 2 diabetes mellitus", "Increased thirst, tiredness",
                    "Check fasting sugar twice a week and limit sweet drinks.", 35, 90, null,
                    List.of(rx("Metformin 500mg", "500 mg", "Twice daily", 30, 60, "With meals"), rx("Gliclazide 80mg", "40 mg", "Once daily", 30, 15, "Before breakfast")), List.of("HBA1C", "FBS", "CREAT")),
            new Case("General Medicine", "Burning stomach pain after meals", "Gastritis", "Upper abdominal burning, bloating",
                    "Avoid spicy food and late meals.", 16, 90, null,
                    List.of(rx("Omeprazole 20mg", "20 mg", "Once daily", 14, 14, "Before breakfast")), List.of("FBC")),
            new Case("Paediatrics", "Cough and mild fever", "Viral upper respiratory infection", "Cough, runny nose, low fever",
                    "Give fluids often. Return if breathing becomes fast or feeding is poor.", 0, 15, null,
                    List.of(rx("Paracetamol Syrup 120mg/5ml", "By weight", "Every 6 hours as needed", 3, 1, "Use the measuring cup")), List.of("FBC")),
            new Case("Paediatrics", "Wheezing at night", "Childhood asthma", "Night cough and wheeze, worse in cold weather",
                    "Always use the spacer. Keep the room free of dust.", 3, 15, null,
                    List.of(rx("Salbutamol Inhaler 100mcg", "2 puffs", "When wheezing", 30, 1, "Use with a spacer")), List.of()),
            new Case("Paediatrics", "Growth check", "Healthy child, normal growth", "No complaints",
                    "Continue a balanced diet. Next check in six months.", 1, 12, null,
                    List.of(rx("Multivitamin Syrup", "5 ml", "Once daily", 30, 1, "After breakfast")), List.of()),
            new Case("Orthopaedics", "Knee pain when walking", "Osteoarthritis of the knee", "Knee pain and morning stiffness",
                    "Do the leg exercises daily and avoid squatting.", 48, 90, null,
                    List.of(rx("Diclofenac Gel 1%", "Thin layer", "Three times daily", 14, 1, "On the skin only"), rx("Calcium + Vitamin D3", "1 tablet", "Once daily", 30, 30, "After lunch")), List.of("XRAY", "URIC")),
            new Case("Orthopaedics", "Lower back pain after lifting", "Lumbar muscle strain", "Back pain without leg weakness",
                    "Stay gently active. Lift with bent knees.", 18, 65, null,
                    List.of(rx("Ibuprofen 400mg", "400 mg", "Three times daily", 5, 15, "After meals")), List.of("XRAY")),
            new Case("Neurology", "Repeated one-sided headaches", "Migraine without aura", "Throbbing headache, light sensitivity",
                    "Keep a headache diary and do not skip meals.", 16, 60, null,
                    List.of(rx("Propranolol 40mg", "40 mg", "Twice daily", 30, 60, "Do not stop suddenly")), List.of("TSH")),
            new Case("Obstetrics & Gynaecology", "Routine antenatal visit", "Normal pregnancy, second trimester", "No complaints, good fetal movement",
                    "Attend the next clinic in four weeks.", 22, 40, Gender.FEMALE,
                    List.of(rx("Folic Acid 5mg", "5 mg", "Once daily", 30, 30, "After breakfast"), rx("Ferrous Sulphate 200mg", "200 mg", "Once daily", 30, 30, "Not with tea")), List.of("FBC", "FBS", "UFR")),
            new Case("Dermatology", "Itchy rash on the arms", "Atopic eczema", "Dry, itchy patches on both forearms",
                    "Use a mild soap and moisturise twice a day.", 16, 90, null,
                    List.of(rx("Hydrocortisone Cream 1%", "Thin layer", "Twice daily", 7, 1, "Affected skin only"), rx("Cetirizine 10mg", "10 mg", "Once at night", 10, 10, "May cause sleepiness")), List.of()),
            new Case("Ear, Nose & Throat", "Sore throat and pain swallowing", "Acute tonsillitis", "Red swollen tonsils, painful swallowing",
                    "Finish the full antibiotic course.", 16, 60, null,
                    List.of(rx("Azithromycin 500mg", "500 mg", "Once daily", 3, 3, "One hour before food"), rx("Paracetamol 500mg", "1 g", "Every 6 hours as needed", 3, 20, "No more than 8 tablets a day")), List.of("FBC")));

    // -------------------------------------------------------------------- seed

    private void seed() {
        Map<String, Department> dept = new LinkedHashMap<>();
        dept.put("Cardiology", department("Cardiology", "4500", "Blood pressure, chest pain, heart rhythm and preventive heart care."));
        dept.put("General Medicine", department("General Medicine", "2500", "Fever, diabetes and long-term condition reviews."));
        dept.put("Paediatrics", department("Paediatrics", "3000", "Care for babies, children and teenagers."));
        dept.put("Orthopaedics", department("Orthopaedics", "3500", "Bones, joints, sports injuries and fractures."));
        dept.put("Neurology", department("Neurology", "5000", "Headache, epilepsy, stroke and nerve conditions."));
        dept.put("Obstetrics & Gynaecology", department("Obstetrics & Gynaecology", "4000", "Pregnancy care and women's health."));
        dept.put("Dermatology", department("Dermatology", "3500", "Skin, hair and nail conditions."));
        dept.put("Ear, Nose & Throat", department("Ear, Nose & Throat", "3500", "Hearing, sinus and throat problems."));

        List<Doctor> team = List.of(
                doctor("Dr. Nimal Jayawardena", dept.get("Cardiology"), "Interventional Cardiology", 21, 1, 5, 9, 13),
                doctor("Dr. Tharushi Wickramasinghe", dept.get("Cardiology"), "Preventive Cardiology", 11, 2, 6, 14, 17),
                doctor("Dr. Kavindu Rathnayake", dept.get("General Medicine"), "Internal Medicine", 14, 1, 6, 8, 12),
                doctor("Dr. Fathima Rizwan", dept.get("General Medicine"), "Diabetes and Endocrinology", 12, 1, 5, 14, 18),
                doctor("Dr. Dilani Gunasekara", dept.get("Paediatrics"), "General Paediatrics", 16, 1, 5, 9, 13),
                doctor("Dr. Arjun Selvanathan", dept.get("Paediatrics"), "Child Respiratory Medicine", 9, 1, 6, 15, 18),
                doctor("Dr. Sivakumar Rajendran", dept.get("Orthopaedics"), "Joint and Trauma Surgery", 18, 1, 5, 13, 17),
                doctor("Dr. Michelle de Kretser", dept.get("Neurology"), "Headache and Epilepsy", 15, 2, 5, 10, 14),
                doctor("Dr. Samanthi Amarasekara", dept.get("Obstetrics & Gynaecology"), "Maternal Medicine", 19, 1, 5, 9, 13),
                doctor("Dr. Ashan Weerakoon", dept.get("Dermatology"), "Clinical Dermatology", 8, 1, 5, 16, 19),
                doctor("Dr. Vasuki Kanagaratnam", dept.get("Ear, Nose & Throat"), "ENT Surgery", 13, 1, 5, 8, 11),
                doctor("Dr. Imran Saleem", dept.get("General Medicine"), "Family Medicine", 7, 3, 7, 9, 13));

        String reception = staff("Gayani Kodikara", Role.RECEPTIONIST);
        staff("Prasad Navaratne", Role.RECEPTIONIST);
        String pharmacist = staff("Shehan Mendis", Role.PHARMACIST);
        staff("Thilini Arumugam", Role.PHARMACIST);

        List<Patient> people = new ArrayList<>();
        for (PersonSpec spec : PATIENTS) {
            people.add(patient(spec, people.size() + 1));
        }

        List<DoctorLeave> approvedLeave = new ArrayList<>();
        approvedLeave.add(leave(team.get(7), 8, 9, "Medical conference in Kandy", LeaveStatus.APPROVED));
        approvedLeave.add(leave(team.get(3), -20, -18, "Family wedding", LeaveStatus.APPROVED));
        leave(team.get(6), 21, 25, "Annual leave", LeaveStatus.PENDING);
        leave(team.get(9), 16, 16, "Personal matter", LeaveStatus.PENDING);
        leave(team.get(2), -9, -8, "Short notice request", LeaveStatus.REJECTED);

        Map<String, Medicine> stock = seedMedicines();
        Map<String, LabTest> tests = seedLabTests();
        Map<Long, LocalDateTime> admittedAt = seedWards(team, people);
        List<Visit> visits = seedAppointments(team, people, approvedLeave, admittedAt);
        // Billing announces each invoice as "new". These are backdated, so drop those announcements.
        notifications.deleteAll();
        seedPrescriptionsAndDispensing(visits, stock, pharmacist);
        seedLabOrders(visits, tests);
        seedNotificationsAndAudit(visits, reception, pharmacist);
    }

    private Department department(String name, String fee, String description) {
        String slug = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
        return departments.save(new Department(name, slug, description, new BigDecimal(fee + ".00")));
    }

    private static String email(String name) {
        return name.replace("Dr. ", "").toLowerCase(Locale.ROOT).replace(' ', '.') + "@example.com";
    }

    private String staff(String name, Role role) {
        users.save(new User(name, email(name), User.NO_PASSWORD, role, "+94 11 000 0000"));
        return name;
    }

    private Doctor doctor(String name, Department department, String specialization, int years,
                          int fromDay, int toDay, int fromHour, int toHour) {
        User user = users.save(new User(name, email(name), User.NO_PASSWORD, Role.DOCTOR, "+94 11 000 0000"));
        Doctor doctor = new Doctor(user, specialization, department,
                department.getConsultationFee().add(BigDecimal.valueOf(years >= 15 ? 500 : 0)));
        doctor.setExperienceYears(years);
        doctor.setLicenseNo(String.format("SAMPLE-%04d", doctors.count() + 1));
        doctor.setBio("Consultant in " + specialization.toLowerCase(Locale.ROOT) + " with " + years + " years of experience.");
        for (int day = fromDay; day <= toDay; day++) {
            doctor.getAvailableSlots().add(new DoctorAvailability(doctor, day, LocalTime.of(fromHour, 0), LocalTime.of(toHour, 0), 30));
        }
        return doctors.save(doctor);
    }

    private Patient patient(PersonSpec spec, int number) {
        String phone = String.format("+94 70 000 %04d", number);
        User user = new User(spec.name(), email(spec.name()), User.NO_PASSWORD, Role.PATIENT, phone);
        user.setCreatedAt(today.minusDays(61 + number).atTime(10, 0));
        Patient patient = new Patient(users.save(user));
        patient.setDob(today.minusYears(spec.age()).minusDays(20 + random.nextInt(300)));
        patient.setGender(spec.gender());
        patient.setBloodGroup(spec.blood());
        patient.setAddress(spec.town() + ", Sri Lanka");
        patient.setAllergies(spec.allergy());
        patient.setEmergencyContact(String.format("Family member, +94 70 000 %04d", 1000 + number));
        patient.setCreatedAt(user.getCreatedAt());
        return patients.save(patient);
    }

    private DoctorLeave leave(Doctor doctor, int from, int to, String reason, LeaveStatus status) {
        DoctorLeave leave = new DoctorLeave(doctor, today.plusDays(from), today.plusDays(to), reason);
        leave.setStatus(status);
        return leaves.save(leave);
    }

    // ---------------------------------------------------------------- pharmacy

    private Map<String, Medicine> seedMedicines() {
        // name | category | unit | price | reorder level | opening stock | days until the older batch expires
        String[] rows = {
                "Paracetamol 500mg|Pain relief|tablet|4.00|300|2400|300", "Paracetamol Syrup 120mg/5ml|Pain relief|bottle|220.00|20|85|210",
                "Ibuprofen 400mg|Pain relief|tablet|12.00|100|520|260", "Diclofenac Gel 1%|Pain relief|tube|380.00|15|48|400",
                "Amlodipine 5mg|Blood pressure|tablet|9.50|200|900|330", "Losartan 50mg|Blood pressure|tablet|14.00|200|860|280",
                "Bisoprolol 2.5mg|Blood pressure|tablet|18.00|150|640|350", "Propranolol 40mg|Blood pressure|tablet|8.00|150|700|24",
                "Atorvastatin 20mg|Cholesterol|tablet|22.00|200|980|410", "Aspirin 75mg|Heart|tablet|3.50|300|1500|370",
                "Clopidogrel 75mg|Heart|tablet|26.00|100|420|290", "Metformin 500mg|Diabetes|tablet|7.00|400|2200|320",
                "Gliclazide 80mg|Diabetes|tablet|11.00|150|600|240", "Insulin Glargine|Diabetes|pen|2450.00|15|9|75",
                "Omeprazole 20mg|Stomach|capsule|13.00|150|720|310", "Domperidone 10mg|Stomach|tablet|8.50|100|380|18",
                "Oral Rehydration Salts|Stomach|sachet|45.00|100|360|500", "Amoxicillin 500mg|Antibiotic|capsule|21.00|150|640|190",
                "Azithromycin 500mg|Antibiotic|tablet|95.00|60|210|270", "Co-amoxiclav 625mg|Antibiotic|tablet|78.00|80|64|230",
                "Cetirizine 10mg|Allergy|tablet|6.00|100|540|360", "Hydrocortisone Cream 1%|Skin|tube|340.00|20|14|140",
                "Salbutamol Inhaler 100mcg|Respiratory|inhaler|890.00|20|62|390", "Prednisolone 5mg|Respiratory|tablet|5.50|100|430|340",
                "Folic Acid 5mg|Supplement|tablet|3.00|200|1100|420", "Ferrous Sulphate 200mg|Supplement|tablet|4.50|200|1050|380",
                "Calcium + Vitamin D3|Supplement|tablet|16.00|150|760|440", "Multivitamin Syrup|Supplement|bottle|520.00|15|40|28",
                "Levothyroxine 50mcg|Thyroid|tablet|10.00|100|82|250", "Saline Nasal Spray|Ear, nose and throat|bottle|460.00|15|37|460"};
        Map<String, Medicine> result = new LinkedHashMap<>();
        LocalDateTime opened = today.minusDays(75).atTime(8, 30);
        for (String row : rows) {
            String[] c = row.split("\\|");
            int number = result.size() + 1, total = Integer.parseInt(c[5]), older = total * 2 / 5, expiry = Integer.parseInt(c[6]);
            Medicine medicine = new Medicine(c[0], String.format("MED-%03d", number), c[1], "Sample Pharma", c[2],
                    new BigDecimal(c[3]), Integer.parseInt(c[4]));
            medicine.setStockQuantity(total);
            medicine = medicines.save(medicine);
            batches.save(new StockBatch(medicine, String.format("B%03d-A", number), today.plusDays(expiry), older));
            batches.save(new StockBatch(medicine, String.format("B%03d-B", number), today.plusDays(expiry + 240), total - older));
            StockMovement in = new StockMovement(medicine, StockMovementType.IN, total, "Opening stock", "OPENING", "System");
            in.setCreatedAt(opened);
            movements.save(in);
            result.put(c[0], medicine);
        }
        return result;
    }

    // -------------------------------------------------------------- laboratory

    private Map<String, LabTest> seedLabTests() {
        Map<String, LabTest> result = new LinkedHashMap<>();
        String[] rows = {
                "FBC|Full Blood Count|Haematology|900|Blood|Hb 11.5 - 16.5|g/dL|4", "ESR|Erythrocyte Sedimentation Rate|Haematology|500|Blood|0 - 20|mm/hr|3",
                "FBS|Fasting Blood Sugar|Biochemistry|450|Blood|70 - 100|mg/dL|3", "HBA1C|HbA1c|Biochemistry|2200|Blood|4.0 - 5.6|%|8",
                "LIPID|Lipid Profile (LDL)|Biochemistry|1900|Blood|Below 130|mg/dL|8", "CREAT|Serum Creatinine|Biochemistry|750|Blood|0.6 - 1.2|mg/dL|5",
                "SGPT|Liver Enzyme (ALT)|Biochemistry|800|Blood|7 - 45|U/L|5", "URIC|Uric Acid|Biochemistry|850|Blood|3.5 - 7.2|mg/dL|5",
                "TSH|Thyroid Stimulating Hormone|Endocrinology|1850|Blood|0.4 - 4.0|mIU/L|12", "DENGUE|Dengue NS1 Antigen|Microbiology|2400|Blood|Negative||4",
                "UFR|Urine Full Report|Microbiology|600|Urine|No protein or sugar||3", "CULT|Urine Culture|Microbiology|1700|Urine|No growth||72",
                "ECG|Electrocardiogram|Cardiology|1500|Recording|Normal sinus rhythm||1", "XRAY|X-Ray|Radiology|2300|Imaging|No abnormality||6",
                "VITD|Vitamin D (25-OH)|Endocrinology|4800|Blood|30 - 100|ng/mL|24"};
        for (String row : rows) {
            String[] c = row.split("\\|");
            result.put(c[0], labTests.save(new LabTest(c[0], c[1], c[2], new BigDecimal(c[3] + ".00"), c[4], c[5],
                    c[6].isBlank() ? null : c[6], Integer.parseInt(c[7]))));
        }
        return result;
    }

    private static final Map<String, String[]> RESULTS = Map.ofEntries(
            Map.entry("FBC", new String[]{"13.2", "12.8", "14.1"}), Map.entry("FBS", new String[]{"94", "128", "142"}),
            Map.entry("HBA1C", new String[]{"6.9", "7.4", "8.1"}), Map.entry("LIPID", new String[]{"118", "146", "162"}),
            Map.entry("CREAT", new String[]{"0.9", "1.0", "1.1"}), Map.entry("URIC", new String[]{"5.8", "6.6", "7.9"}),
            Map.entry("TSH", new String[]{"1.8", "2.6", "3.1"}), Map.entry("DENGUE", new String[]{"Negative"}),
            Map.entry("UFR", new String[]{"No protein or sugar"}), Map.entry("ECG", new String[]{"Normal sinus rhythm"}),
            Map.entry("XRAY", new String[]{"No fracture seen", "Mild joint space narrowing"}));

    private void seedLabOrders(List<Visit> visits, Map<String, LabTest> tests) {
        // Newest first, so open orders belong to recent visits.
        List<Visit> candidates = visits.stream().filter(v -> v.completed() && !v.visit().tests().isEmpty())
                .sorted(Comparator.comparing((Visit v) -> v.appointment().getDateTime()).reversed()).toList();
        int created = 0;
        for (Visit visit : candidates) {
            for (String code : visit.visit().tests()) {
                if (created == 30) {
                    return;
                }
                LabOrderStatus status = created < 4 ? LabOrderStatus.ORDERED : created < 9 ? LabOrderStatus.COLLECTED
                        : created == 15 || created == 24 ? LabOrderStatus.CANCELLED : LabOrderStatus.COMPLETED;
                LabTest test = tests.get(code);
                Appointment appointment = visit.appointment();
                LabOrder order = new LabOrder(appointment.getPatient(), appointment.getDoctor(), test,
                        code.equals("DENGUE") ? LabPriority.URGENT : LabPriority.ROUTINE);
                order.setAppointment(appointment);
                order.setStatus(status);
                order.setOrderedAt(appointment.getDateTime().plusMinutes(20));
                order.setCreatedAt(order.getOrderedAt());
                order.setReferenceRange(test.getReferenceRange());
                if (status == LabOrderStatus.COLLECTED || status == LabOrderStatus.COMPLETED) {
                    order.setCollectedAt(earlier(order.getOrderedAt().plusMinutes(40)));
                    order.setTechnician("Ruwani Costa");
                }
                if (status == LabOrderStatus.COMPLETED) {
                    order.setCompletedAt(earlier(order.getCollectedAt().plusHours(test.getTurnaroundHours())));
                    order.setResultValue(pick(RESULTS.get(code)));
                    order.setResultUnit(test.getUnit());
                    order.setRemarks("Reviewed and released.");
                }
                labOrders.save(order);
                created++;
            }
        }
    }

    // ------------------------------------------------------------------- wards

    /** Returns when each current in-patient was admitted, so no clinic visit overlaps the stay. */
    private Map<Long, LocalDateTime> seedWards(List<Doctor> team, List<Patient> people) {
        List<Bed> icu = ward("Intensive Care Unit", "Critical care", "Level 3", "Round-the-clock monitoring.", "ICU", 6, 22000);
        List<Bed> medical = ward("General Medical Ward", "General", "Level 1", "Adult medical care.", "MED", 12, 6500);
        List<Bed> surgical = ward("Surgical Ward", "Surgical", "Level 2", "Care before and after surgery.", "SUR", 8, 8500);
        List<Bed> maternity = ward("Maternity Ward", "Maternity", "Level 2", "Antenatal and postnatal care.", "MAT", 6, 9500);
        List<Bed> child = ward("Children's Ward", "Paediatric", "Level 1", "A parent can stay with each child.", "CHD", 8, 7000);

        Map<Long, LocalDateTime> admitted = new HashMap<>();
        List<Patient> free = new ArrayList<>(people);
        fill(maternity, 3, free, p -> p.getGender() == Gender.FEMALE && p.getAge() >= 22 && p.getAge() <= 40, team.get(8),
                "Pregnancy, observation before delivery", admitted);
        fill(child, 4, free, p -> p.getAge() < 14, team.get(4), "Bronchitis, needs oxygen monitoring", admitted);
        fill(icu, 4, free, p -> p.getAge() >= 55, team.get(0), "Heart attack, under close monitoring", admitted);
        fill(surgical, 5, free, p -> p.getAge() >= 18, team.get(6), "Fracture repair, recovering after surgery", admitted);
        fill(medical, 8, free, p -> p.getAge() >= 16, team.get(2), "Dengue fever, platelet monitoring", admitted);

        medical.get(11).setStatus(BedStatus.MAINTENANCE);
        beds.save(medical.get(11));

        // Earlier stays end at least ten days ago, before any current stay in the same bed.
        List<Patient> adults = free.stream().filter(p -> p.getAge() >= 18).toList();
        for (int i = 0; i < Math.min(6, adults.size()); i++) {
            int nights = 2 + i % 3;
            Admission stay = new Admission(adults.get(i), team.get(2), medical.get(i), "Chest infection", "Recovered well on antibiotics.");
            stay.setAdmittedAt(today.minusDays(70 + i + nights).atTime(11, 0));
            stay.setDischargedAt(today.minusDays(70 + i).atTime(10, 0));
            stay.setStatus(AdmissionStatus.DISCHARGED);
            stay.setCreatedAt(stay.getAdmittedAt());
            stay = admissions.save(stay);
            settle(billing.createForAdmission(stay, nights, team.get(2).getConsultationFee()), stay.getDischargedAt(), 1.0);
        }
        return admitted;
    }

    private List<Bed> ward(String name, String type, String floor, String description, String prefix, int count, int charge) {
        Ward ward = wards.save(new Ward(name, type, floor, description));
        List<Bed> result = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            result.add(beds.save(new Bed(ward, String.format("%s-%02d", prefix, i), new BigDecimal(charge + ".00"))));
        }
        return result;
    }

    private void fill(List<Bed> ward, int count, List<Patient> free, java.util.function.Predicate<Patient> suitable,
                      Doctor doctor, String diagnosis, Map<Long, LocalDateTime> admitted) {
        for (int i = 0; i < count; i++) {
            Patient patient = free.stream().filter(suitable).findFirst().orElseThrow();
            free.remove(patient);
            Bed bed = ward.get(i);
            bed.setStatus(BedStatus.OCCUPIED);
            beds.save(bed);
            Admission stay = new Admission(patient, doctor, bed, diagnosis, "Stable. Reviewed on the daily ward round.");
            stay.setAdmittedAt(today.minusDays(1 + random.nextInt(5)).atTime(9 + random.nextInt(8), 0));
            stay.setCreatedAt(stay.getAdmittedAt());
            admissions.save(stay);
            admitted.put(patient.getId(), stay.getAdmittedAt());
        }
    }

    // ------------------------------------------------------------ appointments

    private record Visit(Appointment appointment, Case visit) {
        boolean completed() {
            return appointment.getStatus() == AppointmentStatus.COMPLETED;
        }
    }

    private List<Visit> seedAppointments(List<Doctor> team, List<Patient> people, List<DoctorLeave> approvedLeave,
                                         Map<Long, LocalDateTime> admittedAt) {
        record Plan(Doctor doctor, Patient patient, Case visit, LocalDateTime when) {
        }
        List<Plan> plans = new ArrayList<>();
        Set<String> taken = new HashSet<>();
        LocalDateTime now = LocalDateTime.now();
        int past = 0, future = 0;
        for (int attempt = 0; attempt < 20000 && (past < 88 || future < 32); attempt++) {
            boolean wantPast = past < 88;
            LocalDate day = wantPast ? today.minusDays(1 + random.nextInt(60)) : today.plusDays(random.nextInt(15));
            Case visit = CASES.get(random.nextInt(CASES.size()));
            Doctor doctor = pick(team.stream().filter(d -> d.getDepartment().getName().equals(visit.department())).toList());
            Patient patient = people.get(random.nextInt(people.size()));
            DoctorAvailability window = doctor.getAvailableSlots().stream()
                    .filter(s -> s.getDayOfWeek() == day.getDayOfWeek().getValue()).findFirst().orElse(null);
            if (window == null || !visit.fits(patient) || approvedLeave.stream().anyMatch(l -> l.getDoctor() == doctor
                    && !day.isBefore(l.getStartDate()) && !day.isAfter(l.getEndDate()))) {
                continue;
            }
            int slots = (int) (Duration.between(window.getStartTime(), window.getEndTime()).toMinutes() / 30);
            LocalDateTime when = day.atTime(window.getStartTime()).plusMinutes(30L * random.nextInt(slots));
            LocalDateTime stay = admittedAt.get(patient.getId());
            if ((!wantPast && when.isBefore(now)) || (stay != null && !when.plusHours(1).isBefore(stay))
                    || !taken.add("doctor " + doctor.getId() + " " + when)) {
                continue;
            }
            if (!taken.add("patient " + patient.getId() + " " + day)) {
                taken.remove("doctor " + doctor.getId() + " " + when);
                continue;
            }
            plans.add(new Plan(doctor, patient, visit, when));
            if (wantPast) {
                past++;
            } else {
                future++;
            }
        }
        plans.sort(Comparator.comparing(Plan::when));

        List<Visit> result = new ArrayList<>();
        Map<String, Integer> tokens = new HashMap<>();
        for (Plan plan : plans) {
            Appointment a = new Appointment(plan.patient(), plan.doctor(), plan.when(), 30, plan.visit().reason());
            int roll = random.nextInt(100);
            boolean isPast = plan.when().isBefore(now);
            a.setStatus(isPast ? (roll < 80 ? AppointmentStatus.COMPLETED : roll < 91 ? AppointmentStatus.CANCELLED : AppointmentStatus.NO_SHOW)
                    : (roll < 90 ? AppointmentStatus.BOOKED : AppointmentStatus.CANCELLED));
            a.setFee(plan.doctor().getConsultationFee());
            a.setTokenNumber(tokens.merge(plan.doctor().getId() + " " + plan.when().toLocalDate(), 1, Integer::sum));
            a.setCreatedAt(earlier(plan.when().minusDays(2 + random.nextInt(5))));
            a.setUpdatedAt(earlier(plan.when()));
            if (a.getStatus() == AppointmentStatus.COMPLETED) {
                a.setCheckedInAt(plan.when().minusMinutes(10));
                a.setNotes("Visit completed.");
            } else if (a.getStatus() == AppointmentStatus.CANCELLED) {
                a.setNotes("Cancelled at the patient's request.");
            }
            a = appointments.save(a);
            Visit visit = new Visit(a, plan.visit());
            result.add(visit);
            if (visit.completed()) {
                double share = pick(new Double[]{1.0, 1.0, 1.0, 0.5, 0.0});
                settle(billing.generateForAppointment(a), plan.when().plusMinutes(30), share);
            }
        }
        return result;
    }

    /** Dates an invoice to when it would really have been raised, then records its payment. */
    private void settle(Invoice invoice, LocalDateTime raised, double share) {
        invoice.setInvoiceNumber("INV-" + raised.format(DateTimeFormatter.BASIC_ISO_DATE) + "-" + String.format("%04d", ++invoiceCounter));
        invoice.setCreatedAt(raised);
        invoice.setDueDate(raised.toLocalDate().plusDays(14));
        if (share > 0) {
            BigDecimal amount = invoice.getTotalAmount().multiply(BigDecimal.valueOf(share)).setScale(2, RoundingMode.HALF_UP);
            invoice.getPayments().add(new Invoice.Payment(amount,
                    pick(new PaymentMethod[]{PaymentMethod.CASH, PaymentMethod.CARD, PaymentMethod.BANK_TRANSFER}),
                    String.format("SAMPLE-%04d", invoiceCounter), earlier(raised.plusMinutes(25)), "Gayani Kodikara"));
            invoice.setAmountPaid(amount);
            invoice.setStatus(billing.deriveStatus(invoice.getTotalAmount(), amount));
        }
        invoices.saveAndFlush(invoice);
    }

    // ------------------------------------------------- records and dispensing

    private void seedPrescriptionsAndDispensing(List<Visit> visits, Map<String, Medicine> stock, String pharmacist) {
        for (Visit visit : visits) {
            if (!visit.completed() || random.nextInt(100) >= 88) {
                continue;
            }
            Appointment a = visit.appointment();
            LocalDateTime written = a.getDateTime().plusMinutes(20);
            MedicalRecord record = records.save(record(a, visit.visit(), written));

            Prescription prescription = new Prescription();
            prescription.setMedicalRecord(record);
            prescription.setPatient(a.getPatient());
            prescription.setDoctor(a.getDoctor());
            prescription.setAdvice(visit.visit().advice());
            prescription.setCreatedAt(written);
            for (Rx rx : visit.visit().medicines()) {
                Prescription.PrescriptionItem item = new Prescription.PrescriptionItem();
                item.setMedicineName(rx.medicine());
                item.setDosage(rx.dosage());
                item.setFrequency(rx.frequency());
                item.setDurationDays(rx.days());
                item.setQuantity(rx.quantity());
                item.setInstructions(rx.instructions());
                prescription.getItems().add(item);
            }
            prescription = prescriptions.save(prescription);
            record.setPrescription(prescription);
            if (random.nextInt(100) < 75) {
                dispense(prescription, stock, pharmacist, earlier(written.plusMinutes(30)));
            }
        }
    }

    private MedicalRecord record(Appointment a, Case visit, LocalDateTime written) {
        int age = a.getPatient().getAge();
        boolean child = age < 14;
        boolean fever = visit.symptoms().toLowerCase(Locale.ROOT).contains("fever");
        MedicalRecord record = new MedicalRecord();
        record.setAppointment(a);
        record.setPatient(a.getPatient());
        record.setDoctor(a.getDoctor());
        record.setDiagnosis(visit.diagnosis());
        record.setSymptoms(visit.symptoms());
        record.setBloodPressure(child ? "96/62" : visit.diagnosis().contains("hypertension") ? "152/94" : (112 + random.nextInt(16)) + "/" + (70 + random.nextInt(12)));
        record.setPulse(child ? 92 + random.nextInt(16) : 66 + random.nextInt(20));
        record.setTemperature(fever ? 38.1 : 36.7);
        record.setWeight(child ? 9 + age * 2.6 : 52.0 + random.nextInt(28));
        record.setHeight(child ? 78 + age * 6.0 : 152.0 + random.nextInt(24));
        record.setSpo2(97 + random.nextInt(3));
        record.setNotes("Findings discussed with the patient. " + visit.advice());
        record.setFollowUpDate(a.getDateTime().toLocalDate().plusDays(28));
        record.setCreatedAt(written);
        record.setUpdatedAt(written);
        return record;
    }

    /** Takes stock from the batch that expires first, as the pharmacy screen does. */
    private void dispense(Prescription prescription, Map<String, Medicine> stock, String pharmacist, LocalDateTime when) {
        if (prescription.getItems().stream().anyMatch(i -> stock.get(i.getMedicineName()).getStockQuantity() < i.getQuantity())) {
            return;
        }
        Dispense dispense = new Dispense();
        dispense.setPrescription(prescription);
        dispense.setPatient(prescription.getPatient());
        dispense.setDispensedBy(pharmacist);
        dispense.setCreatedAt(when);
        BigDecimal total = BigDecimal.ZERO;
        for (Prescription.PrescriptionItem item : prescription.getItems()) {
            Medicine medicine = stock.get(item.getMedicineName());
            int left = item.getQuantity();
            for (StockBatch batch : batches.findAll().stream().filter(b -> b.getMedicine().getId().equals(medicine.getId()))
                    .sorted(Comparator.comparing(StockBatch::getExpiryDate)).toList()) {
                int take = Math.min(left, batch.getQuantity());
                batch.setQuantity(batch.getQuantity() - take);
                left -= take;
                batches.save(batch);
            }
            medicine.setStockQuantity(medicine.getStockQuantity() - item.getQuantity());
            medicines.save(medicine);
            BigDecimal amount = medicine.getPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
            total = total.add(amount);
            dispense.getItems().add(new Dispense.DispenseItem(medicine.getName(), item.getQuantity(), medicine.getPrice(), amount));
            StockMovement out = new StockMovement(medicine, StockMovementType.OUT, item.getQuantity(), "Dispensed",
                    "RX-" + prescription.getId(), pharmacist);
            out.setCreatedAt(when);
            movements.save(out);
        }
        dispense.setTotalAmount(total);
        dispenses.save(dispense);
    }

    // --------------------------------------------------- notifications, audit

    private void seedNotificationsAndAudit(List<Visit> visits, String reception, String pharmacist) {
        for (Visit visit : visits) {
            Appointment a = visit.appointment();
            if (a.getStatus() == AppointmentStatus.BOOKED) {
                notify(a.getPatient().getUser(), "Appointment confirmed", "Your visit with " + a.getDoctor().getUser().getName()
                        + " is booked. Your token is #" + a.getTokenNumber() + ".", NotificationType.APPOINTMENT, "/patient/appointments", a.getCreatedAt());
                audit(reception, "RECEPTIONIST", "RECEPTION_BOOK_APPOINTMENT", "Appointment", a.getId(), a.getCreatedAt());
            } else if (visit.completed() && a.getDateTime().isAfter(today.minusDays(14).atStartOfDay())) {
                audit(a.getDoctor().getUser().getName(), "DOCTOR", "COMPLETE_APPOINTMENT", "Appointment", a.getId(), a.getDateTime().plusMinutes(25));
            }
        }
        dispenses.findAll().stream().filter(d -> d.getCreatedAt().isAfter(today.minusDays(14).atStartOfDay()))
                .forEach(d -> audit(pharmacist, "PHARMACIST", "DISPENSE_PRESCRIPTION", "Dispense", d.getId(), d.getCreatedAt()));
        long low = medicines.countLowStock();
        for (User admin : users.findByRoleOrderByNameAsc(Role.ADMIN)) {
            notify(admin, "Low stock", low + " medicines are at or below their reorder level.", NotificationType.PHARMACY, "/admin/pharmacy", LocalDateTime.now());
            notify(admin, "Leave requests waiting", "Two doctors have asked for leave.", NotificationType.SYSTEM, "/admin/leaves", LocalDateTime.now());
        }
    }

    private void notify(User user, String title, String message, NotificationType type, String link, LocalDateTime when) {
        Notification notification = new Notification(user, title, message, type, link);
        notification.setCreatedAt(when);
        notifications.save(notification);
    }

    private void audit(String actor, String role, String action, String entity, Long id, LocalDateTime when) {
        AuditLog entry = new AuditLog(actor, role, action, entity, String.valueOf(id), "Sample data", "127.0.0.1");
        entry.setCreatedAt(earlier(when));
        audits.save(entry);
    }

    // ----------------------------------------------------------------- helpers

    /** Nothing in the sample data may claim to have happened in the future. */
    private static LocalDateTime earlier(LocalDateTime when) {
        LocalDateTime now = LocalDateTime.now();
        return when.isAfter(now) ? now : when;
    }

    private <T> T pick(List<T> options) {
        return options.get(random.nextInt(options.size()));
    }

    private <T> T pick(T[] options) {
        return options[random.nextInt(options.length)];
    }
}
