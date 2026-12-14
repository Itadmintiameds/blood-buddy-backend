package bloodbuddy.backend.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/** Prescription images or PDFs a recipient is about to upload for a blood request, one entry per file. */
@Getter
@Setter
public class PrescriptionUploadRequest {

    @NotEmpty(message = "files must not be empty")
    @Size(max = 5, message = "At most 5 prescription files can be attached")
    private List<@Valid @NotNull File> files;

    @Getter
    @Setter
    public static class File {

        @NotBlank(message = "contentType is required")
        private String contentType;

        @NotNull(message = "sizeBytes is required")
        @Positive(message = "sizeBytes must be greater than 0")
        private Long sizeBytes;
    }
}
