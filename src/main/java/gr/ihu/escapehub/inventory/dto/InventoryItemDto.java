package gr.ihu.escapehub.inventory.dto;

public record InventoryItemDto(
        String id,
        String title,
        String description,
        String sourceExhibit,
        boolean shared,
        String authorNickname,
        boolean handwritten
) {
    public InventoryItemDto(
            String id,
            String title,
            String description,
            String sourceExhibit,
            boolean shared
    ){
        this(id, title,description,sourceExhibit,shared,null,false);
    }

    public InventoryItemDto withShared(boolean shared) {
        return new InventoryItemDto(id, title, description, sourceExhibit, shared, authorNickname, handwritten);
    }
}