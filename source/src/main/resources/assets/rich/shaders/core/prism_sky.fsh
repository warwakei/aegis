#version 150
layout(std140) uniform SkyData { vec4 screen; vec4 look; };
in vec2 uv;
out vec4 fragColor;

vec3 unpackRGB(float c) {
    return mod(floor(c/vec3(65536.,256.,1.)),256.)/255.;
}
float hash(vec2 p) {
    vec3 h=fract(vec3(p.xyx)*vec3(.1031,.103,.0973));
    h+=dot(h,h.yzx+33.33);
    return fract((h.x+h.y)*h.z);
}
float noise(vec2 p) {
    vec2 i=floor(p),f=fract(p);
    f=f*f*(3.-2.*f);
    return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),mix(hash(i+vec2(0,1)),hash(i+1.),f.x),f.y);
}
float halo(float d,float w){return exp(-abs(d)/w);}
float stars(vec2 p,float t,float px) {
    vec2 id=floor(p), v=fract(p)-.5;
    float h=hash(id);
    v+=(vec2(hash(id+83.),hash(id-154.))-.5)*.8;
    float d=length(v);
    return smoothstep(.72,1.,h)*(.65+.35*sin(t+h*94.))*
        (halo(d,.016)*.35+1.-smoothstep(.0,max(.012,px),d));
}
void main() {
    float t=screen.z;
    vec2 ratio=vec2(screen.x/screen.y,1.);
    vec2 cursor=vec2(screen.w-.5,.5-look.x);
    vec2 p=(uv-.5)*ratio+cursor*.014;
    float px=1./screen.y;
    vec3 cyan=mix(vec3(.23,.77,1.),unpackRGB(look.y),.52);
    vec3 violet=mix(vec3(.63,.29,1.),unpackRGB(look.z),.45);
    vec3 hue=mix(violet,cyan,smoothstep(-.55,.55,p.x));
    float horizon=-.235;
    float sea=max(0.,horizon-p.y);
    float flow=noise(vec2(p.x*24.+t*.42,sea*390.-t*1.6));
    float ripple=(flow-.5)*sea;
    vec2 sky=vec2(p.x+ripple*.18,horizon+abs(p.y-horizon)+ripple*.57);
    vec3 c=vec3(.013,.022,.066)+hue*(.085+.49*halo(sky.y-horizon,.138));
    c+=hue*.12*noise(sky*3.+vec2(.1*t,0.));
    c+=stars(sky*43.+cursor*.4,t*.58,px*46.)*vec3(.8,.87,1.);
    c+=stars(sky*22.-cursor*.45,t*.37,px*31.)*hue;
    // A backlit disc, with a much narrower inner edge than outer atmosphere.
    vec2 moon=sky-vec2(.0,.053);
    float r=length(moon), rad=.223+.002*sin(t*.4);
    float d=r-rad;
    float key=.5+.5*dot(moon/max(r,.001),vec2(cos(t*.18),sin(t*.18)));
    float eclipse=1.-smoothstep(-px,px,d);
    c+=hue*(.31+.46*key)*halo(d,.052);
    c=mix(c,vec3(.025,.027,.077)+hue*(.065+.21*halo(d,.032)),eclipse);
    c+=hue*.47*halo(d,.006)+vec3(.84,.9,1.)*halo(d,px*.89)*(.32+.68*key);
    c+=hue*pow(key,45.)*halo(d,.019)*.54;
    // Two drifting aurora curtains reflected in the water.
    for(int i=0;i<2;++i){
        float k=float(i);
        float x=sky.x+.16*sin(.25*t+sky.y*3.+k*3.);
        float base=-.15+.28*sin(2.6*x+3.1*k+.27*t)+.07*sin(8.*x-.18*t);
        float delta=sky.y-base;
        float folds=noise(vec2(35.*x+delta*5.,.32*t+k))
                  +.38*noise(vec2(x*152.+delta*18.,.55*t));
        float curtain=halo(delta,.145)*smoothstep(-.03,.095,delta)*(.31+folds);
        float veil=smoothstep(.04,.57,abs(sky.x))*(1.-.86*eclipse);
        c+=mix(cyan,violet,k)*veil*(.54*curtain+.21*halo(delta,.015)+.23*halo(delta,.002));
    }
    if(sea>0.){
        c*=vec3(.49,.57,.72)*(.4+.62*flow)*exp(-sea*4.4);
        c+=hue*pow(flow,6.)*halo(p.x,.36)*.62;
    }
    c+=hue*(.26*halo(p.y-horizon,.006)+.09*halo(p.y-horizon,.03));
    c*=1.-.48*smoothstep(.21,.76,length(uv-.5));
    c+=(hash(gl_FragCoord.xy)-.5)*.008;
    fragColor=vec4(c,1.);
}
