package com.daejeongwang.uoscrazydaejeon.service;

import com.daejeongwang.uoscrazydaejeon.config.RedisConfig;
import com.daejeongwang.uoscrazydaejeon.dto.RecommendationSession;
import com.daejeongwang.uoscrazydaejeon.dto.response.RecommendedPlaceResponse;
import com.daejeongwang.uoscrazydaejeon.entity.Place;
import com.daejeongwang.uoscrazydaejeon.repository.PlaceClickLogRepository;
import com.daejeongwang.uoscrazydaejeon.repository.PlaceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.serializer.RedisSerializer;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RecommendationSessionServiceTest {

    private RedisSerializer<Object> serializer;
    private ValueOperations<String, Object> values;
    private RecommendationSessionService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        serializer = (RedisSerializer<Object>) new RedisConfig()
                .redisTemplate(mock(RedisConnectionFactory.class))
                .getValueSerializer();
        values = mock(ValueOperations.class);
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        when(redisTemplate.opsForValue()).thenReturn(values);

        PlaceRepository placeRepository = mock(PlaceRepository.class);
        Place place = mock(Place.class);
        when(place.getId()).thenReturn(10L);
        when(place.getTag()).thenReturn("베이커리,디저트");
        when(placeRepository.findAllById(any())).thenReturn(List.of(place));
        PlaceClickLogRepository clickLogRepository = mock(PlaceClickLogRepository.class);
        when(clickLogRepository.countByPlaceIdsAndClickedAtBetween(any(), any(), any())).thenReturn(List.of());

        service = new RecommendationSessionService(
                redisTemplate, placeRepository, clickLogRepository, Clock.systemUTC());
    }

    @Test
    void 세션_조회_시_태그는_DB의_장소_태그를_돌려준다() {
        RecommendationSession session = RecommendationSession.builder()
                .memberId(2L)
                .parentPlaceId(1L)
                .recommendations(List.of(RecommendedPlaceResponse.builder().placeId(10L).reason("이유").build()))
                .createdAt(LocalDateTime.now())
                .build();
        when(values.get(anyString())).thenReturn(serializer.deserialize(serializer.serialize(session)));

        var result = service.getSession(2L, UUID.randomUUID());

        assertThat(result.recommendations().get(0).tag()).isEqualTo("베이커리,디저트");
    }

    @Test
    void 태그가_함께_저장된_기존_세션도_읽을_수_있다() {
        String json = """
                {"@class":"com.daejeongwang.uoscrazydaejeon.dto.RecommendationSession","memberId":2,"parentPlaceId":1,\
                "recommendations":["java.util.ImmutableCollections$ListN",[{"@class":"com.daejeongwang.uoscrazydaejeon.dto.response.RecommendedPlaceResponse","placeId":10,"tag":"관광지,중구","reason":"이유"}]],\
                "createdAt":"2027-01-01T11:56:27"}""";
        when(values.get(anyString())).thenReturn(serializer.deserialize(json.getBytes(StandardCharsets.UTF_8)));

        var result = service.getSession(2L, UUID.randomUUID());

        assertThat(result.recommendations().get(0).tag()).isEqualTo("베이커리,디저트");
        assertThat(result.recommendations().get(0).reason()).isEqualTo("이유");
    }
}
