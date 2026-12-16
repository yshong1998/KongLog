package my.konglog.tag;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TagRepository extends JpaRepository<Tag, Long> {

    /**
     * 게시 글이 하나라도 붙은 태그와, 태그마다 붙은 게시 글 수를 읽는다.
     *
     * <p>글에서 출발해 태그로 묶는다. 그래서 글이 없는 태그와 초안에만 붙은 태그는 처음부터 나오지 않는다.
     * 순서는 정하지 않는다. 정렬은 부르는 쪽에서 한다.
     */
    @Query("""
            select new my.konglog.tag.TagResponse(t.name, count(p))
            from Post p join p.tags t
            where p.status = my.konglog.post.PostStatus.PUBLISHED
            group by t.name
            """)
    List<TagResponse> findWithPublishedPostCount();

    /**
     * 모든 태그와, 태그마다 붙은 글 수를 읽는다. 초안도 센다.
     *
     * <p>태그에서 출발해 태그마다 글을 센다. 그래서 어느 글에도 붙지 않은 태그도 0으로 나온다.
     * 순서는 정하지 않는다. 정렬은 부르는 쪽에서 한다.
     */
    @Query("""
            select new my.konglog.tag.AdminTagResponse(
                t.name,
                (select count(p) from Post p join p.tags pt where pt = t))
            from Tag t
            """)
    List<AdminTagResponse> findAllWithPostCount();

    /**
     * 이름이 같은 태그를 찾는다. 대소문자는 구분하지 않는다.
     *
     * <p>소문자로 바꾸는 일은 DB의 lower()가 한다. 태그가 겹치는지 지키는 색인(uq_tag_name_lower)과 같은 기준이다.
     */
    @Query("select t from Tag t where lower(t.name) = lower(:name)")
    Optional<Tag> findByNameIgnoringCase(String name);
}
