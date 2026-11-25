package platform.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import platform.dto.request.TestAnswerInput;
import platform.dto.request.TestSubmitRequest;
import platform.dto.response.PublicTestView;
import platform.services.PublicTestService;

/** Passage d'un test par le candidat : le jeton du lien reçu par e-mail suffit (pas de connexion). */
@RestController
@RequestMapping("/api/public/tests/{token}")
@RequiredArgsConstructor
public class PublicTestController {

    private final PublicTestService service;

    @GetMapping
    public PublicTestView view(@PathVariable String token) {
        return service.view(token);
    }

    /** Démarre le minuteur. Appelé deux fois, renvoie simplement le passage en cours. */
    @PostMapping("/start")
    public PublicTestView start(@PathVariable String token) {
        return service.start(token);
    }

    /** Sauvegarde automatique d'une réponse. */
    @PutMapping("/answers")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saveAnswer(@PathVariable String token, @Valid @RequestBody TestAnswerInput input) {
        service.saveAnswer(token, input);
    }

    @PostMapping("/submit")
    public PublicTestView submit(@PathVariable String token, @Valid @RequestBody(required = false) TestSubmitRequest request) {
        return service.submit(token, request);
    }
}
