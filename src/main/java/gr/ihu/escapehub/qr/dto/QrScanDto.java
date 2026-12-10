package gr.ihu.escapehub.qr.dto;

import java.util.List;

public class QrScanDto {

    public static class ScanRequest {
        private String exhibitId;

        public ScanRequest() {
        }

        public ScanRequest(String exhibitId) {
            this.exhibitId = exhibitId;
        }

        public String getExhibitId() {
            return exhibitId;
        }

        public void setExhibitId(String exhibitId) {
            this.exhibitId = exhibitId;
        }
    }

    public static class ScanResponse {
        private String exhibitId;
        private String title;
        private boolean valid;
        private boolean isDecoy;
        private Integer revealedYear;
        private String message;
        private List<String> scannedIds;
        private int foundCount;
        private int totalRequired;
        private boolean allFound;

        public ScanResponse() {
        }

        public ScanResponse(
                String exhibitId,
                String title,
                boolean valid,
                boolean isDecoy,
                Integer revealedYear,
                String message,
                List<String> scannedIds,
                int foundCount,
                int totalRequired,
                boolean allFound
        ) {
            this.exhibitId = exhibitId;
            this.title = title;
            this.valid = valid;
            this.isDecoy = isDecoy;
            this.revealedYear = revealedYear;
            this.message = message;
            this.scannedIds = scannedIds;
            this.foundCount = foundCount;
            this.totalRequired = totalRequired;
            this.allFound = allFound;
        }

        public String getExhibitId() {
            return exhibitId;
        }

        public void setExhibitId(String exhibitId) {
            this.exhibitId = exhibitId;
        }

        public String getTitle() {
            return title;
        }

        public void setTitle(String title) {
            this.title = title;
        }

        public boolean isValid() {
            return valid;
        }

        public void setValid(boolean valid) {
            this.valid = valid;
        }

        public boolean getIsDecoy() {
            return isDecoy;
        }

        public void setIsDecoy(boolean isDecoy) {
            this.isDecoy = isDecoy;
        }

        public Integer getRevealedYear() {
            return revealedYear;
        }

        public void setRevealedYear(Integer revealedYear) {
            this.revealedYear = revealedYear;
        }

        public String getMessage() {
            return message;
        }

        public void setMessage(String message) {
            this.message = message;
        }

        public List<String> getScannedIds() {
            return scannedIds;
        }

        public void setScannedIds(List<String> scannedIds) {
            this.scannedIds = scannedIds;
        }

        public int getFoundCount() {
            return foundCount;
        }

        public void setFoundCount(int foundCount) {
            this.foundCount = foundCount;
        }

        public int getTotalRequired() {
            return totalRequired;
        }

        public void setTotalRequired(int totalRequired) {
            this.totalRequired = totalRequired;
        }

        public boolean isAllFound() {
            return allFound;
        }

        public void setAllFound(boolean allFound) {
            this.allFound = allFound;
        }
    }

    public static class StatusResponse {
        private List<String> scannedIds;
        private int foundCount;
        private int totalRequired;
        private boolean allFound;

        public StatusResponse() {
        }

        public StatusResponse(List<String> scannedIds, int foundCount, int totalRequired, boolean allFound) {
            this.scannedIds = scannedIds;
            this.foundCount = foundCount;
            this.totalRequired = totalRequired;
            this.allFound = allFound;
        }

        public List<String> getScannedIds() {
            return scannedIds;
        }

        public void setScannedIds(List<String> scannedIds) {
            this.scannedIds = scannedIds;
        }

        public int getFoundCount() {
            return foundCount;
        }

        public void setFoundCount(int foundCount) {
            this.foundCount = foundCount;
        }

        public int getTotalRequired() {
            return totalRequired;
        }

        public void setTotalRequired(int totalRequired) {
            this.totalRequired = totalRequired;
        }

        public boolean isAllFound() {
            return allFound;
        }

        public void setAllFound(boolean allFound) {
            this.allFound = allFound;
        }
    }
}