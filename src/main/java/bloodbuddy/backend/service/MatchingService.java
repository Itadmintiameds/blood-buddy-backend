package bloodbuddy.backend.service;

import bloodbuddy.backend.entity.BloodCentres;
import bloodbuddy.backend.entity.BloodRequest;
import bloodbuddy.backend.entity.BloodRequestCentre;
import bloodbuddy.backend.entity.Inventory;
import bloodbuddy.backend.entity.Notification;
import bloodbuddy.backend.repository.BloodRequestCentreRepository;
import bloodbuddy.backend.repository.InventoryRepository;
import bloodbuddy.backend.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class MatchingService {

    private static final String SYSTEM_ACTOR = "SYSTEM";

    private final InventoryRepository inventoryRepository;
    private final BloodRequestCentreRepository bloodRequestCentreRepository;
    private final NotificationRepository notificationRepository;
    private final NotificationService notificationService;

    public MatchingService(InventoryRepository inventoryRepository,
                           BloodRequestCentreRepository bloodRequestCentreRepository,
                           NotificationRepository notificationRepository,
                           NotificationService notificationService) {
        this.inventoryRepository = inventoryRepository;
        this.bloodRequestCentreRepository = bloodRequestCentreRepository;
        this.notificationRepository = notificationRepository;
        this.notificationService = notificationService;
    }

    /**
     * Finds centres near the recipient that stock the requested group + component, writes one
     * detail row per matched centre plus a single notification, and hands off to the (deferred)
     * message sender. Returns the number of matched centres; zero means admin donor outreach.
     * Requests for a hospital that only uses its own blood bank are never matched, so the
     * recipient is not sent centre details that hospital would not accept.
     */
    @Transactional
    public int matchAndNotify(BloodRequest request) {
        if (request.getHospital() != null && request.getHospital().usesOwnBloodBankOnly()) {
            return 0;
        }

        List<Inventory> matches = inventoryRepository.findMatchingStock(
                request.getBloodGroup().getBloodGroupId(),
                request.getBloodComponent().getBloodComponentId(),
                request.getPincode(),
                request.getCity(),
                request.getDistrict());

        if (matches.isEmpty()) {
            return 0;
        }

        LocalDateTime now = LocalDateTime.now();
        List<BloodCentres> matchedCentres = matches.stream().map(Inventory::getBloodCentre).toList();

        // One row per matched centre surfaced to this request.
        for (BloodCentres centre : matchedCentres) {
            BloodRequestCentre match = new BloodRequestCentre();
            match.setBloodRequest(request);
            match.setBloodCentre(centre);
            match.setMatchedAt(now);
            match.setCreatedBy(SYSTEM_ACTOR);
            bloodRequestCentreRepository.save(match);
        }

        // Hand off to the WhatsApp sender; the matched inventory carries per-centre units. The
        // sender never throws, so its outcome is recorded on the single notification row below.
        NotificationResult result = notificationService.sendCentreDetails(request, matches);

        // One notification per request (one message); the message lists every matched centre,
        // so no per-centre notification rows and no join table are needed.
        Notification notification = new Notification();
        notification.setBloodRequest(request);
        notification.setChannel("WHATSAPP");
        notification.setToMobile(request.getMobileNumber());
        notification.setDeliveryStatus(result.deliveryStatus());
        notification.setProviderMessageId(result.providerMessageId());
        notification.setFailureReason(result.failureReason());
        if (result.isSent()) {
            notification.setSentAt(now);
        }
        notification.setCreatedAt(now);
        notification.setCreatedBy(SYSTEM_ACTOR);
        notificationRepository.save(notification);

        return matchedCentres.size();
    }
}
