package co.unicauca.saberpro.question.testdoubles;

import co.unicauca.saberpro.question.access.IQuestionRepository;
import co.unicauca.saberpro.question.access.PagedResult;
import co.unicauca.saberpro.question.access.QuestionFilterCriteria;
import co.unicauca.saberpro.question.domain.Question;
import co.unicauca.saberpro.question.domain.QuestionVersion;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Doble de prueba de {@link IQuestionRepository} en memoria, para probar los
 * casos de uso sin base de datos. Permite simular que guardar falla.
 */
public class InMemoryQuestionRepository implements IQuestionRepository {

    private final Map<String, Question> questions = new LinkedHashMap<>();
    private final List<QuestionVersion> versions = new ArrayList<>();
    private boolean failWrites;

    /** A partir de ahora toda escritura responde false, como si la base de datos fallara. */
    public InMemoryQuestionRepository failingWrites() {
        this.failWrites = true;
        return this;
    }

    @Override
    public boolean save(Question question) {
        if (failWrites || questions.containsKey(question.getId())) {
            return false;
        }
        questions.put(question.getId(), question);
        return true;
    }

    @Override
    public boolean update(Question question) {
        if (failWrites || !questions.containsKey(question.getId())) {
            return false;
        }
        questions.put(question.getId(), question);
        return true;
    }

    @Override
    public Optional<Question> findById(String id) {
        return Optional.ofNullable(questions.get(id));
    }

    @Override
    public PagedResult<Question> search(QuestionFilterCriteria criteria) {
        List<Question> matching = questions.values().stream()
                .filter(q -> criteria.getAuthorLogin() == null || q.isAuthoredBy(criteria.getAuthorLogin()))
                .filter(q -> criteria.getStatus() == null || q.getStatus() == criteria.getStatus())
                .sorted(Comparator.comparing(Question::getCreatedAt).reversed())
                .toList();
        int from = Math.min((criteria.getPage() - 1) * criteria.getPageSize(), matching.size());
        int to = Math.min(from + criteria.getPageSize(), matching.size());
        return new PagedResult<>(matching.subList(from, to), criteria.getPage(), criteria.getPageSize(),
                matching.size());
    }

    @Override
    public boolean saveRevision(QuestionVersion archived, Question improved) {
        if (failWrites || !questions.containsKey(improved.getId())) {
            return false;
        }
        versions.add(archived);
        questions.put(improved.getId(), improved);
        return true;
    }

    @Override
    public List<QuestionVersion> findVersions(String questionId) {
        return versions.stream().filter(v -> v.questionId().equals(questionId))
                .sorted(Comparator.comparingInt(QuestionVersion::version)).toList();
    }
}
