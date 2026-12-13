package com.duan.clouddrive.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RecycleItemVO {

    private Long id;
    /** file / folder / share */
    private String type;
    private String name;
    private Long size;
    private Long parentId;
    private LocalDateTime deletedTime;
}
