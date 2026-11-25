package platform.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import platform.entities.ApplicationAnswer;
import platform.enums.QuestionType;

import java.util.List;

/** Relit une réponse enregistrée : un choix multiple est stocké sous forme de tableau JSON. */
@Component
@RequiredArgsConstructor
public class ApplicationAnswerReader {

    private final ObjectMapper objectMapper;

    public List<String> values(ApplicationAnswer a) {
        if (a.getAnswerText() == null) return List.of();
        if (a.getQuestionType() == QuestionType.CHOIX_MULTIPLE) {
            try {
                return objectMapper.readValue(a.getAnswerText(), new TypeReference<List<String>>() {});
            } catch (JsonProcessingException e) {
                return List.of(a.getAnswerText());
            }
        }
        return List.of(a.getAnswerText());
    }
}
