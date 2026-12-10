package com.maidweapon.port.fox.challenge;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Block;

/** Native-only set extension. Every visible block lies beyond the existing combat walls. */
final class BlackFoxShadowScenery {
    private static final Block MASONRY=Blocks.POLISHED_BLACKSTONE_BRICKS, RIM=Blocks.DEEPSLATE_TILES,
            DARK=Blocks.POLISHED_BASALT, LAMP=Blocks.SEA_LANTERN;
    static void ensure(ServerLevel level,BlockPos home) {
        BlockPos marker=home.offset(0,-10,0);
        if(level.getBlockState(marker).is(Blocks.BEDROCK)) return;
        // The distant sanctuary rises behind the original sealed gate, not over the fighting floor.
        for(int x=-15;x<=15;x++) {
            for(int z=39;z<=45;z++) {
                put(level,home,x,-1,z,RIM);
                if(Math.abs(x)<14) put(level,home,x,0,z,MASONRY);
            }
            if(Math.abs(x)>5 && Math.abs(x)<13)
                for(int y=2;y<=6-Math.abs(x)%3;y++) put(level,home,x,y,43,DARK);
        }
        for(int x:new int[]{-12,-6,6,12}) {
            for(int y=1;y<=13+(Math.abs(x)==6?3:0);y++)
                for(int dx=-1;dx<=1;dx++)
                    for(int dz=0;dz<2;dz++) put(level,home,x+dx,y,42+dz,y%5==0?RIM:MASONRY);
            for(int y:new int[]{4,9,12}) put(level,home,x,y,41,LAMP);
        }
        for(int x=-16;x<=16;x++) {
            for(int z=39;z<=46;z++) {
                int h=13+Math.max(0,5-Math.abs(x)/3)-(z>=41&&z<=44?0:1)+(Math.abs(x)>=14?3:0);
                put(level,home,x,h,z,RIM);
                if(Math.abs(x)%4==1 && z==41) put(level,home,x,h-1,z,Blocks.OXIDIZED_COPPER);
            }
            if(Math.abs(x)<=8) put(level,home,x,20-Math.abs(x)/3,44,MASONRY);
        }
        for(int side:new int[]{-1,1}) for(int i=0;i<4;i++) {
            // Broken lantern causeways and high gates give the fog near, middle and far silhouettes.
            int x=side*(28+3*i), z= -18+i*15, height=6+(i*5)%9;
            for(int dx=-3;dx<=3;dx++) for(int dz=-3;dz<=3;dz++)
                if(Math.abs(dx)+Math.abs(dz)<=5) put(level,home,x+dx,-1-i%2,z+dz,RIM);
            for(int j=0;j<height;j++) for(int k=-1;k<=1;k++)
                if((j+k+i)%7!=5 || k==0) put(level,home,x+k,j-i%2,z,j%4==0?RIM:DARK);
            put(level,home,x,height-i%2,z,Blocks.SOUL_LANTERN);
            if(i%2==0) {
                for(int dz=0;dz<=6;dz++) put(level,home,x,height-i%2+1+(dz/4),z+dz,RIM);
                for(int j=2;j<=height-1;j++) put(level,home,x,j-i%2,z+5,MASONRY);
                put(level,home,x,3-i%2,z+5,Blocks.CRYING_OBSIDIAN);
            }
        }
        level.setBlock(marker,Blocks.BEDROCK.defaultBlockState(),2|16);
    }
    private static void put(ServerLevel level,BlockPos home,int x,int y,int z,Block block) {
        if(Math.max(Math.abs(x),Math.abs(z))<=FoxChallengeArena.RADIUS+1) return;
        var at=home.offset(x,y,z);
        if(level.isEmptyBlock(at)) level.setBlock(at,block.defaultBlockState(),2|16);
    }
    private BlackFoxShadowScenery() { }
}
