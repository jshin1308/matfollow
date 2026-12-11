package com.matfollow.support;

import com.matfollow.content.application.CatalogAdminService;
import com.matfollow.content.application.CatalogAdminService.ChannelInput;
import com.matfollow.content.application.MediaAdminService;
import com.matfollow.content.application.MediaAdminService.MediaInput;
import com.matfollow.content.application.MediaAdminService.Menu;
import com.matfollow.content.application.MediaAdminService.PublishChecklist;
import com.matfollow.place.application.PlaceAdminService;
import com.matfollow.place.application.PlaceAdminService.ManualPlace;
import com.matfollow.place.persistence.PlaceHourRow;
import com.matfollow.place.persistence.PlaceLinkRow;
import com.matfollow.shared.security.AdminActor;
import java.net.InetAddress;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 로컬 실행과 공개 화면 E2E용 보기 콘텐츠. 가게가 하나도 없을 때만 운영 API와 같은 서비스로 가게·영상·근거를 만들어 공개한다. 이름과 영상 번호는 모두 지어낸
 * 값이다. {@link LocalDevData}가 소유자를 만든 뒤에 돈다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class LocalSampleContent {

  /** E2E가 찾는 가게 이름(근거 두 개, 영업시간·링크 있음). */
  public static final String FEATURED_PLACE = "을지로 골목 칼국수";

  private static final Logger log = LoggerFactory.getLogger(LocalSampleContent.class);

  private static final PublishChecklist CHECKED =
      new PublishChecklist(true, true, true, true, true);

  record SamplePlace(String name, String address, double lng, double lat, String sigungu) {

    String locality() {
      return address.split(" ")[1];
    }
  }

  @Bean
  @Order(10)
  ApplicationRunner sampleContent(
      JdbcTemplate jdbc,
      PlaceAdminService places,
      CatalogAdminService catalog,
      MediaAdminService media) {
    return args -> {
      Integer count = jdbc.queryForObject("select count(*) from app.places", Integer.class);
      if (count == null || count > 0) {
        return;
      }
      var owner =
          jdbc.queryForMap(
              "select u.id, u.public_id from app.users u join app.admins a on a.user_id = u.id"
                  + " where a.role_code = 'owner' and a.ends_at is null limit 1");
      AdminActor actor =
          new AdminActor(
              (UUID) owner.get("id"),
              (String) owner.get("public_id"),
              InetAddress.getLoopbackAddress());

      var host = catalog.createPerson(actor, "김맛길");
      var guest = catalog.createPerson(actor, "박한끼");
      long channel =
          catalog
              .createChannel(actor, new ChannelInput(null, "matgil", "맛길 따라", host.publicId()))
              .id();

      List<SamplePlace> samples =
          List.of(
              new SamplePlace(FEATURED_PLACE, "서울특별시 중구 을지로 100", 126.9912, 37.5663, "11140"),
              new SamplePlace("충무로 노포 수육집", "서울특별시 중구 충무로 20", 126.9935, 37.5612, "11140"),
              new SamplePlace("명동 국밥", "서울특별시 중구 명동길 30", 126.9850, 37.5637, "11140"),
              new SamplePlace("시청 앞 냉면", "서울특별시 중구 세종대로 110", 126.9779, 37.5665, "11140"),
              new SamplePlace("종로 빈대떡", "서울특별시 종로구 종로 200", 126.9990, 37.5704, "11110"),
              new SamplePlace("광화문 백반", "서울특별시 종로구 새문안로 50", 126.9740, 37.5709, "11110"),
              new SamplePlace("을지로3가 전집", "서울특별시 중구 을지로 150", 126.9925, 37.5660, "11140"));
      List<String> placeIds = new ArrayList<>();
      for (SamplePlace s : samples) {
        var p =
            places.createManual(
                actor,
                new ManualPlace(
                    s.name(), s.address(), s.lng(), s.lat(), null, null, s.sigungu(), true));
        placeIds.add(p.place().publicId());
      }
      // 견본 가게는 모두 한식이다(지도 음식 종류 필터, 결정 기록 0036).
      jdbc.update("update app.places set food_group = 'korean'");

      String featured = placeIds.getFirst();
      List<PlaceHourRow> hours = new ArrayList<>();
      for (int day = 1; day <= 6; day++) {
        boolean late = day >= 5; // 금·토는 다음 날 01시까지
        hours.add(
            new PlaceHourRow(
                day,
                LocalTime.of(11, 0),
                LocalTime.of(late ? 1 : 21, 0),
                late,
                false,
                "브레이크 타임 15:00~17:00"));
      }
      hours.add(new PlaceHourRow(7, null, null, false, true, null));
      places.replaceHours(actor, featured, places.get(featured).etag(), hours);
      places.replaceLinks(
          actor,
          featured,
          places.get(featured).etag(),
          List.of(
              new PlaceLinkRow(null, "kakao_map", null, "https://map.kakao.com/link/map/1"),
              new PlaceLinkRow(null, "naver_booking", null, "https://booking.naver.com/sample")));
      places.recordStatus(actor, placeIds.get(3), "closed", LocalDate.of(2026, 11, 30), "현장 확인");

      String[] videos = {"aAaAaAaAaA1", "bBbBbBbBbB2", "cCcCcCcCcC3", "dDdDdDdDdD4"};
      String[] titles = {"을지로 골목 한 바퀴", "중구 노포 세 곳", "비 오는 날 국물", "종로 저녁 산책"};
      int[][] placeOrder = {{0, 1}, {1, 2, 3}, {0, 4}, {4, 5, 6}};
      for (int i = 0; i < videos.length; i++) {
        var m =
            media.create(
                actor,
                "https://www.youtube.com/watch?v=" + videos[i],
                new MediaInput(
                    channel, null, titles[i], LocalDate.of(2026, 11, 1 + i * 7), i == 2, null));
        String mediaId = m.media().publicId();
        if (i == 1) {
          media.replacePeople(
              actor,
              mediaId,
              m.etag(),
              List.of(
                  new MediaAdminService.PersonRole(host.publicId(), "host"),
                  new MediaAdminService.PersonRole(guest.publicId(), "guest")));
        }
        int scene = 95;
        for (int index : placeOrder[i]) {
          var visit =
              media.linkPlace(actor, mediaId, media.get(mediaId).etag(), placeIds.get(index));
          long visitId = visit.visit().id();
          visit =
              media.updateVisit(
                  actor,
                  visitId,
                  visit.etag(),
                  scene,
                  samples.get(index).name() + " 대표 메뉴를 먹어 봄",
                  null);
          visit = media.replaceMenus(actor, visitId, visit.etag(), List.of(new Menu("칼국수", null)));
          media.publish(actor, visitId, visit.etag(), CHECKED);
          scene += 240;
        }
      }
      log.info("보기 콘텐츠를 만들었습니다: 가게 {}곳, 영상 {}개", placeIds.size(), videos.length);
    };
  }
}
