package aleosh.dev.repertoire.core.api;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

public final class ApiProblemFactory {

    private ApiProblemFactory() {
    }

    public static ProblemDetail create(
            HttpStatusCode status,
            String code,
            String title,
            String detail,
            @Nullable String instancePath
    ) {
        return create(status, code, title, detail, instancePath, null);
    }

    public static ProblemDetail create(
            HttpStatusCode status,
            String code,
            String title,
            String detail,
            @Nullable String instancePath,
            @Nullable List<String> errors
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("urn:repertoire:problem:" + code.toLowerCase(Locale.ROOT).replace('_', '-')));
        problem.setTitle(title);
        if (instancePath != null && !instancePath.isBlank()) {
            problem.setInstance(URI.create(instancePath));
        }
        problem.setProperty("code", code);
        problem.setProperty("timestamp", Instant.now().toString());
        if (errors != null && !errors.isEmpty()) {
            problem.setProperty("errors", errors);
        }
        return problem;
    }
}
