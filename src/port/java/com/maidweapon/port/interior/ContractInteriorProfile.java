package com.maidweapon.port.interior;

/** Original five permanent space stages, shared player mastery, no favorability-generated furniture. */
public record ContractInteriorProfile(int spaceStage,int warmthStage){
    public static final int MAX_SPACE_STAGE=5,MAX_WARMTH_STAGE=6;
    public static ContractInteriorProfile from(int mastery,int favorability){
        int level=Math.max(1,Math.min(10,mastery));
        return new ContractInteriorProfile(Math.min(5,(level-1)/2+1),Math.min(6,Math.max(0,Math.min(384,favorability))/64+1));
    }
}
