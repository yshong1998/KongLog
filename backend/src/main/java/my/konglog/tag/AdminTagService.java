package my.konglog.tag;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 글을 쓰는 쪽(관리자 화면)이 태그를 다루는 기능. 초안에만 붙은 태그도 다룬다. */
@Service
@RequiredArgsConstructor
public class AdminTagService {

    private final TagRepository tagRepository;

    /**
     * 모든 태그와 태그마다 붙은 글 수. 이름순이다.
     *
     * <p>글 수에는 초안도 센다. 어느 글에도 붙지 않은 태그도 글 수 0으로 나온다. 에디터가 태그를 추천할 때 쓴다.
     */
    @Transactional(readOnly = true)
    public AdminTagListResponse getAllTags() {
        // DB가 아니라 여기서 정렬한다. 글의 태그 순서와 같은 기준으로 맞추기 위해서다.
        List<AdminTagResponse> tags = tagRepository.findAllWithPostCount().stream()
                .sorted(Comparator.comparing(AdminTagResponse::name))
                .toList();
        return new AdminTagListResponse(tags);
    }

    /**
     * 받은 이름의 태그들을 돌려준다. 이미 있는 태그는 그대로 쓰고, 없는 태그는 새로 만든다.
     *
     * <p>이미 있는 태그와 대소문자만 다른 이름이면 새로 만들지 않는다. 표기는 기존 것을 유지한다. 받은 이름들 안에
     * 같은 태그가 여러 번 있으면 하나로 합친다.
     *
     * <p>글을 저장하는 트랜잭션 안에서 부른다. 글 저장이 실패하면 여기서 만든 태그도 함께 되돌려진다.
     *
     * @param names 태그 이름들. 다듬기 전의 값이다
     * @throws InvalidTagNameException 이름 규칙에 맞지 않는 이름이 있을 때
     */
    @Transactional
    public Set<Tag> findOrCreate(List<String> names) {
        // 이름을 모두 확인한 뒤에 저장을 시작한다. 뒤쪽 이름이 규칙에 맞지 않을 때 앞쪽 태그만 만들어지지 않게 한다.
        List<Tag> candidates = names.stream().map(AdminTagService::newTag).toList();

        Set<Tag> tags = new LinkedHashSet<>();
        for (Tag candidate : candidates) {
            // 새 태그는 만들자마자 DB에 들어간다. 그래서 뒤에 같은 이름이 또 와도 여기서 찾는다.
            tags.add(tagRepository
                    .findByNameIgnoringCase(candidate.getName())
                    .orElseGet(() -> tagRepository.save(candidate)));
        }
        return tags;
    }

    /** 이름을 다듬어 태그를 만든다. 아직 저장하지 않는다. */
    private static Tag newTag(String name) {
        try {
            return new Tag(name);
        } catch (IllegalArgumentException e) {
            throw new InvalidTagNameException(e.getMessage());
        }
    }
}
