package com.daejeongwang.uoscrazydaejeon;

import com.daejeongwang.uoscrazydaejeon.dto.response.RewardDrawResponse;
import com.daejeongwang.uoscrazydaejeon.entity.Member;
import com.daejeongwang.uoscrazydaejeon.entity.Place;
import com.daejeongwang.uoscrazydaejeon.entity.Receipt;
import com.daejeongwang.uoscrazydaejeon.entity.RewardItem;
import com.daejeongwang.uoscrazydaejeon.entity.VisitedPlace;
import com.daejeongwang.uoscrazydaejeon.repository.MemberRepository;
import com.daejeongwang.uoscrazydaejeon.repository.PlaceRepository;
import com.daejeongwang.uoscrazydaejeon.repository.ReceiptRepository;
import com.daejeongwang.uoscrazydaejeon.repository.RewardItemRepository;
import com.daejeongwang.uoscrazydaejeon.repository.VisitedPlaceRepository;
import com.daejeongwang.uoscrazydaejeon.service.RewardDrawService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 한 방문에 영수증이 여러 건 쌓였을 때의 뽑기를 실제 MySQL에서 검증한다. (Docker 필요) */
@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create", // disposable MySQL container is removed after tests
        "spring.jpa.show-sql=false"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(RewardDrawService.class)
@Testcontainers
class RewardDrawIntegrationTest {

    @Container
    static final MySQLContainer mysql = new MySQLContainer("mysql:8.0.36")
            .withDatabaseName("daejeoniac_test")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void mysqlProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", mysql::getJdbcUrl);
        registry.add("spring.datasource.username", mysql::getUsername);
        registry.add("spring.datasource.password", mysql::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
    }

    @Autowired private MemberRepository memberRepository;
    @Autowired private PlaceRepository placeRepository;
    @Autowired private VisitedPlaceRepository visitedPlaceRepository;
    @Autowired private ReceiptRepository receiptRepository;
    @Autowired private RewardItemRepository rewardItemRepository;
    @Autowired private RewardDrawService rewardDrawService;

    @Test
    void drawsWithApprovedReceipt_whenRejectedReceiptsRemain() {
        VisitedPlace visit = newVisit();
        newReceipt(visit, Receipt.ReceiptStatus.REJECTED);
        newReceipt(visit, Receipt.ReceiptStatus.REJECTED);
        Receipt approved = newReceipt(visit, Receipt.ReceiptStatus.APPROVED);
        rewardItemRepository.saveAndFlush(RewardItem.builder()
                .probability(1.0)
                .itemType(RewardItem.RewardItemType.POINT)
                .rewardValue(10)
                .build());

        RewardDrawResponse response = rewardDrawService.drawReward(visit.getMember().getId(), visit.getId());

        assertThat(response.receiptId()).isEqualTo(approved.getId());
        assertThat(response.rewardValue()).isEqualTo(10);
    }

    @Test
    void rejectsDraw_whenNoReceiptIsApproved() {
        VisitedPlace visit = newVisit();
        newReceipt(visit, Receipt.ReceiptStatus.REJECTED);
        newReceipt(visit, Receipt.ReceiptStatus.REJECTED);

        assertThatThrownBy(() -> rewardDrawService.drawReward(visit.getMember().getId(), visit.getId()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private VisitedPlace newVisit() {
        String uid = UUID.randomUUID().toString();
        Member member = memberRepository.saveAndFlush(Member.create(
                "draw-" + uid, Member.Role.USER, "password", "tester", "test-" + uid
        ));
        Place place = placeRepository.saveAndFlush(Place.builder().placeName("draw-test-" + uid).build());
        return visitedPlaceRepository.saveAndFlush(VisitedPlace.builder()
                .member(member)
                .place(place)
                .build());
    }

    private Receipt newReceipt(VisitedPlace visit, Receipt.ReceiptStatus status) {
        UUID uuid = UUID.randomUUID();
        return receiptRepository.saveAndFlush(Receipt.builder()
                .visitedPlace(visit)
                .receiptUuid(uuid)
                .objectKey("receipt/" + uuid + ".jpg")
                .requestedAt(Instant.now())
                .verifyStatus(status)
                .verificationType(Receipt.VerificationType.RECEIPT)
                .build());
    }
}
