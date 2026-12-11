package com.matfollow.content.application;

import com.matfollow.content.persistence.ChannelRow;
import com.matfollow.content.persistence.ContentAdminMapper;
import com.matfollow.content.persistence.PersonRefRow;
import com.matfollow.content.persistence.PersonRow;
import com.matfollow.content.persistence.ProgramRow;
import com.matfollow.shared.audit.AuditTrail;
import com.matfollow.shared.error.ApiException;
import com.matfollow.shared.error.ProblemCode;
import com.matfollow.shared.id.PublicIds;
import com.matfollow.shared.security.AdminActor;
import com.matfollow.shared.text.Slugs;
import com.matfollow.shared.web.Etags;
import com.matfollow.shared.web.PageTokens;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 출연자·채널·프로그램 관리(FR-ADMIN-16, API 명세서 9.3). 출연자 사진 칸은 두지 않는다(POL-NAME-04). 이름에 금지 표현이 있는지는 화면이 저장
 * 전에 알린다(FR-ADMIN-34, 개발 3단계 금지어 기능).
 */
@Service
@Transactional
public class CatalogAdminService {

  static final int PERSON_SLUG_MAX = 80;

  private final ContentAdminMapper content;
  private final AuditTrail audit;

  public CatalogAdminService(ContentAdminMapper content, AuditTrail audit) {
    this.content = content;
    this.audit = audit;
  }

  public record Page<T>(List<T> items, String nextPageToken) {}

  public record ProgramDetail(ProgramRow program, List<PersonRefRow> hosts) {

    public String etag() {
      return Etags.of("program", program.id(), program.updatedAt());
    }
  }

  public static String etag(PersonRow person) {
    return Etags.of("person", person.id(), person.updatedAt());
  }

  public static String etag(ChannelRow channel) {
    return Etags.of("channel", channel.id(), channel.updatedAt());
  }

  // 출연자

  @Transactional(readOnly = true)
  public Page<PersonRow> people(
      @Nullable String query, boolean deleted, @Nullable Integer pageSize, @Nullable String token) {
    String scope = "people|" + query + "|" + deleted;
    Long after = afterId(PageTokens.decode(token, scope));
    int size = PageTokens.pageSize(pageSize);
    List<PersonRow> rows = content.searchPeople(blank(query), deleted, after, size + 1);
    return page(rows, size, scope, PersonRow::id);
  }

  @Transactional(readOnly = true)
  public PersonRow person(String publicId) {
    PersonRow row = content.findPerson(publicId);
    if (row == null) {
      throw notFound("출연자");
    }
    return row;
  }

  public PersonRow createPerson(AdminActor actor, String name) {
    String publicId = PublicIds.next();
    content.insertPerson(publicId, Slugs.of(name, PERSON_SLUG_MAX), name, actor.userId());
    audit.record(actor, "create", "people", publicId, null, Map.of("name", name));
    return person(publicId);
  }

  public PersonRow renamePerson(
      AdminActor actor, String publicId, @Nullable String ifMatch, String name) {
    PersonRow before = lockPerson(publicId, ifMatch);
    content.updatePerson(before.id(), Slugs.of(name, PERSON_SLUG_MAX), name, actor.userId());
    audit.record(actor, "edit", "people", publicId, null, AuditTrail.change(before.name(), name));
    return person(publicId);
  }

  public void deletePerson(AdminActor actor, String publicId, @Nullable String ifMatch) {
    PersonRow person = lockPerson(publicId, ifMatch);
    content.markPersonDeleted(person.id(), actor.userId());
    audit.record(actor, "delete", "people", publicId);
  }

  private PersonRow lockPerson(String publicId, @Nullable String ifMatch) {
    PersonRow person = content.lockPerson(publicId);
    if (person == null || person.deletedAt() != null) {
      throw notFound("출연자");
    }
    Etags.requireMatch(ifMatch, etag(person));
    return person;
  }

  /** 지우지 않은 출연자의 내부 번호. 없으면 422. */
  long personId(String publicId) {
    PersonRow person = content.findPerson(publicId);
    if (person == null || person.deletedAt() != null) {
      throw new ApiException(ProblemCode.BUSINESS_RULE_VIOLATION, "없는 출연자입니다: " + publicId);
    }
    return person.id();
  }

  // 채널

  public record ChannelInput(
      @Nullable String externalId,
      @Nullable String handle,
      String name,
      @Nullable String ownerPersonId) {}

  @Transactional(readOnly = true)
  public Page<ChannelRow> channels(
      @Nullable String query, @Nullable Integer pageSize, @Nullable String token) {
    String scope = "channels|" + query;
    Long after = afterId(PageTokens.decode(token, scope));
    int size = PageTokens.pageSize(pageSize);
    return page(content.searchChannels(blank(query), after, size + 1), size, scope, ChannelRow::id);
  }

  @Transactional(readOnly = true)
  public ChannelRow channel(long id) {
    ChannelRow row = content.findChannel(id);
    if (row == null) {
      throw notFound("채널");
    }
    return row;
  }

  public ChannelRow createChannel(AdminActor actor, ChannelInput input) {
    checkExternalId(input.externalId(), 0);
    long id =
        content.insertChannel(
            "youtube",
            input.externalId(),
            input.handle(),
            input.name(),
            input.ownerPersonId() == null ? null : personId(input.ownerPersonId()),
            actor.userId());
    audit.record(actor, "create", "channels", id, null, Map.of("name", input.name()));
    return channel(id);
  }

  public ChannelRow updateChannel(
      AdminActor actor, long id, @Nullable String ifMatch, ChannelInput input) {
    ChannelRow before = content.lockChannel(id);
    if (before == null || before.deletedAt() != null) {
      throw notFound("채널");
    }
    Etags.requireMatch(ifMatch, etag(before));
    checkExternalId(input.externalId(), id);
    content.updateChannel(
        id,
        input.externalId(),
        input.handle(),
        input.name(),
        input.ownerPersonId() == null ? null : personId(input.ownerPersonId()),
        actor.userId());
    ChannelRow after = channel(id);
    audit.record(
        actor, "edit", "channels", id, null, AuditTrail.change(before.name(), after.name()));
    return after;
  }

  public void deleteChannel(AdminActor actor, long id, @Nullable String ifMatch) {
    ChannelRow channel = content.lockChannel(id);
    if (channel == null || channel.deletedAt() != null) {
      throw notFound("채널");
    }
    Etags.requireMatch(ifMatch, etag(channel));
    content.markChannelDeleted(id, actor.userId());
    audit.record(actor, "delete", "channels", id);
  }

  /** 지우지 않은 채널인지 확인한다. 없으면 422. */
  ChannelRow activeChannel(long id) {
    ChannelRow channel = content.findChannel(id);
    if (channel == null || channel.deletedAt() != null) {
      throw new ApiException(ProblemCode.BUSINESS_RULE_VIOLATION, "없는 채널입니다: " + id);
    }
    return channel;
  }

  private void checkExternalId(@Nullable String externalId, long exceptId) {
    if (externalId != null && content.channelExternalIdTaken("youtube", externalId, exceptId)) {
      throw new ApiException(ProblemCode.ALREADY_EXISTS, "이미 등록된 채널 ID입니다: " + externalId);
    }
  }

  // 프로그램

  @Transactional(readOnly = true)
  public List<ProgramDetail> programs(@Nullable Long channelId) {
    List<ProgramRow> rows = content.findPrograms(channelId);
    if (rows.isEmpty()) {
      return List.of();
    }
    List<PersonRefRow> hosts = content.findProgramHosts(rows.stream().map(ProgramRow::id).toList());
    return rows.stream()
        .map(row ->
            new ProgramDetail(row, hosts.stream().filter(h -> h.ownerId() == row.id()).toList()))
        .toList();
  }

  @Transactional(readOnly = true)
  public ProgramDetail program(long id) {
    ProgramRow row = content.findProgram(id);
    if (row == null) {
      throw notFound("프로그램");
    }
    return new ProgramDetail(row, content.findProgramHosts(List.of(id)));
  }

  public ProgramDetail createProgram(AdminActor actor, long channelId, String name) {
    activeChannel(channelId);
    long id = content.insertProgram(channelId, name, actor.userId());
    audit.record(actor, "create", "programs", id, null, Map.of("name", name));
    return program(id);
  }

  public ProgramDetail renameProgram(
      AdminActor actor, long id, @Nullable String ifMatch, String name) {
    ProgramRow before = lockProgram(id, ifMatch);
    content.updateProgram(id, name, actor.userId());
    audit.record(actor, "edit", "programs", id, null, AuditTrail.change(before.name(), name));
    return program(id);
  }

  public void deleteProgram(AdminActor actor, long id, @Nullable String ifMatch) {
    lockProgram(id, ifMatch);
    content.markProgramDeleted(id, actor.userId());
    audit.record(actor, "delete", "programs", id);
  }

  /** 고정 출연자를 통째로 바꾼다. 콘텐츠 출연자의 기본값이 된다(FR-ADMIN-08). */
  public ProgramDetail replaceHosts(
      AdminActor actor, long id, @Nullable String ifMatch, List<String> personPublicIds) {
    lockProgram(id, ifMatch);
    Set<String> unique = new LinkedHashSet<>(personPublicIds);
    List<PersonRefRow> before = content.findProgramHosts(List.of(id));
    content.deleteProgramHosts(id);
    for (String publicId : unique) {
      content.insertProgramHost(id, personId(publicId), actor.userId());
    }
    content.touchProgram(id, actor.userId());
    audit.record(
        actor,
        "edit",
        "program_hosts",
        id,
        null,
        AuditTrail.change(
            before.stream().map(PersonRefRow::publicId).toList(), List.copyOf(unique)));
    return program(id);
  }

  /** 지우지 않은 프로그램이 그 채널의 것인지 확인한다. 아니면 422. */
  void checkProgramOf(long programId, long channelId) {
    ProgramRow program = content.findProgram(programId);
    if (program == null || program.deletedAt() != null || program.channelId() != channelId) {
      throw new ApiException(ProblemCode.BUSINESS_RULE_VIOLATION, "그 채널의 프로그램이 아닙니다: " + programId);
    }
  }

  private ProgramRow lockProgram(long id, @Nullable String ifMatch) {
    ProgramRow program = content.lockProgram(id);
    if (program == null || program.deletedAt() != null) {
      throw notFound("프로그램");
    }
    Etags.requireMatch(ifMatch, Etags.of("program", program.id(), program.updatedAt()));
    return program;
  }

  // 공통

  static @Nullable String blank(@Nullable String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }

  static @Nullable Long afterId(@Nullable List<String> key) {
    if (key == null) {
      return null;
    }
    try {
      return Long.parseLong(key.getFirst());
    } catch (NumberFormatException ex) {
      throw new ApiException(ProblemCode.INVALID_PAGE_TOKEN, "pageToken이 올바르지 않습니다.");
    }
  }

  static <T> Page<T> page(
      List<T> rows, int size, String scope, java.util.function.ToLongFunction<T> id) {
    if (rows.size() <= size) {
      return new Page<>(rows, "");
    }
    List<T> items = rows.subList(0, size);
    return new Page<>(
        items, PageTokens.encode(scope, List.of(Long.toString(id.applyAsLong(items.getLast())))));
  }

  static ApiException notFound(String what) {
    return new ApiException(ProblemCode.NOT_FOUND, what + "을(를) 찾을 수 없습니다.");
  }
}
