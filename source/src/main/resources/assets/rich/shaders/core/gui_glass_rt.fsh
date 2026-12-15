#version 150

layout(std140) uniform BlurData {
    vec4 rect;
    vec4 screen;
    vec4 framebufferSize; // z selects captured glass, w is its layer opacity
    vec4 radii;
    vec4 color;
    vec4 lens;     // bend, width, dispersion, specular
    vec4 grade;    // saturation, contrast, exposure, automatic tint
    vec4 finish;   // grain, light angle, edge diffusion, jitter
    vec4 material; // tint, diffusion, dark edge, clarity
    vec4 pointer;  // local position, intensity, material expansion
};

in vec2 fragCoord;
in vec2 pixelCoord;
in vec2 texCoord;
in vec2 rectSize;
in vec4 cornerRadii;
in float guiScale;
in float blurRadius;
in vec2 texelSize;
in vec4 tintColor;

out vec4 fragColor;
uniform sampler2D Sampler0;
uniform sampler2D OriginalScene;
uniform sampler2D LiveOptics;
uniform sampler2D FrostLevel;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);


// Entries contain refracted lateral travel, optical path, Fresnel fraction
// and distance to the internally reflected hit, measured in bevel widths.
layout(std140) uniform OpticalProfile {
    vec4 rayTable[128];
};

vec4 optics(float u) {
    float index = clamp(u * 128.0 - 0.5, 0.0, 127.0);
    int left = int(index);
    return mix(rayTable[left], rayTable[min(left + 1,127)], fract(index));
}

// A panel may straddle atlas rows. Never interpolate into another widget.
// The packing matches tools/live_glass.hlsl, one ray path per physical texel
// at full resolution, reconstructed in local coordinates when budget limited.
vec4 opticalTexel(ivec2 p, ivec2 extent, int offset, int band) {
    p=clamp(p,ivec2(0),extent-1);
    int i=offset+p.y*extent.x+p.x;
    return texelFetch(LiveOptics,ivec2(2*(i & 1023)+band,i >> 10),0);
}
vec4 spectrumDelta;
vec4 traceResult(vec4 fallback) {
    spectrumDelta=vec4(0.);
    if (radii.y>=0.) return fallback;
    int offset=int(-radii.y)-1;
    ivec2 extent=ivec2(radii.zw);
    vec2 samplePos=fragCoord*vec2(extent)-.5;
    ivec2 p=ivec2(floor(samplePos));
    vec2 f=fract(samplePos);
    vec4 a=opticalTexel(p,extent,offset,0);
    vec4 b=opticalTexel(p+ivec2(1,0),extent,offset,0);
    vec4 c=opticalTexel(p+ivec2(0,1),extent,offset,0);
    vec4 d=opticalTexel(p+ivec2(1),extent,offset,0);
    vec4 weights=vec4((1.-f.x)*(1.-f.y),f.x*(1.-f.y),(1.-f.x)*f.y,f.x*f.y);
    weights*=step(vec4(.001),vec4(a.g,b.g,c.g,d.g));
    float total=dot(weights,vec4(1.));
    if(total<.001) return fallback;
    vec4 v=(a*weights.x+b*weights.y+c*weights.z+d*weights.w)/total;
    if(v.r>0. || v.b>.046) {
        vec4 bands = opticalTexel(p,extent,offset,1)*weights.x
                    +opticalTexel(p+ivec2(1,0),extent,offset,1)*weights.y
                    +opticalTexel(p+ivec2(0,1),extent,offset,1)*weights.z
                    +opticalTexel(p+ivec2(1),extent,offset,1)*weights.w;
        spectrumDelta=(bands*(255./total)-128.)*(lens.z/127.)*vec4(.04,.04,.5,.5);
    }
    return vec4(v.r*1.5,v.g*2.5,v.b,(v.a*255.-128.)*(3./127.));
}

vec2 safeUV(vec2 p) { return clamp(p,texelSize*.5,1.0-texelSize*.5); }
vec3 scene(vec2 p) { return texture(Sampler0,safeUV(p)).rgb; }

float roundedBox(vec2 p, vec2 halfSize, float radius) {
    vec2 q = abs(p) - halfSize + radius;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}

vec2 pixelJitter() {
    vec2 pixel = floor(gl_FragCoord.xy);
    return fract(52.9829189 * fract(vec2(
        dot(pixel, vec2(0.06711056, 0.00583715)),
        dot(pixel, vec2(0.023052, 0.083245))
    ))) - 0.5;
}

// Texture locked to the panel, not the camera. Smoothly interpolate random
// control points instead of changing the shape discontinuously every frame.
float seed(vec2 p) {
    vec3 v=fract(p.xyx*vec3(.1031,.1030,.0973));
    v+=dot(v,v.yzx+33.33);
    return fract((v.x+v.y)*v.z)*2.-1.;
}
float field(vec2 p) {
    vec2 k=floor(p), f=fract(p);
    f=f*f*f*(f*(f*6.-15.)+10.);
    return mix(mix(seed(k),seed(k+vec2(1,0)),f.x),
               mix(seed(k+vec2(0,1)),seed(k+1.),f.x),f.y);
}

float bell(float x) { return exp(-x*x); }

// Peak-normalized GGX distribution for the two area lights. The microfacet
// half-vector uses panel coordinates (+Y down), while UV reads use +Y up.
float glint(vec3 n, vec3 light, float roughness) {
    vec3 h = normalize(light + vec3(0.,0.,1.));
    float ndh = max(dot(n,h),0.);
    float a2 = roughness*roughness;
    float lobe = a2 / max(1.0 + (a2-1.0)*ndh*ndh,.0001);
    return lobe*lobe*max(dot(n,light),0.);
}

vec3 brightPass(vec3 c) {
    float peak = max(c.r,max(c.g,c.b));
    return c*smoothstep(.56,1.,peak)*(.45+.55*dot(c,LUMA));
}

// Reflection on the polished rear coating. Keep high-frequency reflected
// features separate from the transmission filter.
vec3 splitReflection(vec2 p, vec2 offset) {
    return vec3(texture(OriginalScene,safeUV(p+offset)).r,
                texture(OriginalScene,safeUV(p)).g,
                texture(OriginalScene,safeUV(p-offset)).b);
}

// Air -> dielectric, for unpolarized light. At normal incidence R ~= .0426.
// Use separate s/p reflectances instead of raising the whole image contrast.
vec3 dielectric(float cosine, vec3 eta) {
    float ci = clamp(cosine,0.,1.);
    vec3 ct = sqrt(max(vec3(0.),1.-(1.-ci*ci)/(eta*eta)));
    vec3 rs = (ci-eta*ct)/(ci+eta*ct);
    vec3 rp = (eta*ci-ct)/(eta*ci+ct);
    return .5*(rs*rs+rp*rp);
}

// Cauchy approximation, wavelengths in microns. Anchor the green ray to the
// measured DXR profile. Scale the red and blue travel by their Snell slopes.
vec3 glassIndex(float strength) {
    vec3 wavelength=vec3(.6563,.5461,.4358);
    return vec3(1.52)+strength*.006*(1./(wavelength*wavelength)-1./(.5461*.5461));
}
vec3 pathOffsets(float sine, vec3 eta, float lengthInGlass) {
    float ci=sqrt(max(0.,1.-sine*sine));
    vec3 st=sine/eta;
    vec3 ct=sqrt(max(vec3(0.),1.-st*st));
    vec3 travel=lengthInGlass*(sine*ct-ci*st);
    return travel-travel.g;
}

// Elliptical GGX with Smith masking. Peak normalized for an artistic area light.
float brushed(vec3 normal3, vec3 tangent3, vec3 lightDir, vec2 alpha) {
    vec3 halfDir=normalize(lightDir+vec3(0.,0.,1.));
    vec3 bitangent=cross(normal3,tangent3);
    vec2 h=vec2(dot(tangent3,halfDir),dot(bitangent,halfDir))/alpha;
    float nh=max(dot(normal3,halfDir),0.);
    float nl=max(dot(normal3,lightDir),0.);
    float d=dot(h,h)+nh*nh;
    vec2 l=alpha*vec2(dot(tangent3,lightDir),dot(bitangent,lightDir));
    float masking=2.*nl/max(.0001,nl+sqrt(nl*nl+dot(l,l)));
    return nl*masking/max(.0001,d*d);
}

// Tinted line-spread function for narrow sources on polished glass.
vec3 streak(vec2 origin, vec2 axis, vec2 split) {
    vec3 sum=vec3(0.);
    for(int i=1;i<=4;i++) {
        float x=float(i);
        vec2 shift=axis*(x*x*.61)+split*x*.32;
        sum+=(brightPass(scene(origin+shift))+brightPass(scene(origin-shift)))/(x*x);
    }
    return sum*.35122;
}

void main() {
    // A negative radius is a connector, with the axis specified by its magnitude.
    if(radii.x<0.) {
        bool vertical=radii.x< -1.5;
        vec2 st=(vertical?fragCoord.yx:fragCoord)*2.-1.;
        vec2 dims=vertical?rectSize.yx:rectSize;
        float neck=mix(.55,.14,smoothstep(0.,30.,dims.x));
        float halfSpan=sqrt(neck*neck+.80*st.x*st.x);
        float sd=(abs(st.y)-halfSpan)*dims.y*.5;
        float aa=max(.25,fwidth(sd));
        float mask=1.-smoothstep(-aa,aa,sd);
        vec2 bend=vec2(-st.x*.32,st.y);
        vec3 light=scene(texCoord+(vertical?bend.yx:bend)*texelSize*5.);
        vec3 liquid=mix(light,tintColor.rgb,.52)+vec3(.38)*exp(-abs(sd)*1.8);
        fragColor=vec4(liquid,mask*framebufferSize.w);
        return;
    }
    vec2 center = pixelCoord - rectSize * 0.5;
    float radius = min(cornerRadii.x, min(rectSize.x, rectSize.y) * 0.5);
    float dist = roundedBox(center, rectSize * 0.5, radius);
    float feather = max(fwidth(dist), 0.5 / guiScale);
    float coverage = 1.0 - smoothstep(-feather, feather, dist);
    if (coverage <= 0.001) discard;

    // The bevel follows the closest straight edge and rounds off at the corners.
    vec2 edgeDistance = abs(center) - rectSize * 0.5 + radius;
    vec2 corner = max(edgeDistance, 0.0);
    float side = smoothstep(-1.75, 1.75, edgeDistance.x - edgeDistance.y);
    vec2 direction = normalize(vec2(side, 1.0 - side));
    if (dot(corner, corner) > 0.0001) direction = normalize(corner);
    vec2 normal = direction * mix(vec2(-1.0), vec2(1.0), step(vec2(0.0), center));

    vec2 N = vec2(normal.x,-normal.y);
    vec2 T = vec2(-N.y,N.x);
    float width = max(.01,min(min(rectSize.x,rectSize.y)*.5,
        clamp(min(rectSize.x,rectSize.y)*.32,3.,15.)*lens.y));
    vec2 local=pixelCoord*guiScale;
    vec2 anchor=local-normal*dist*guiScale;
    float micro=field(anchor/3.);
    float relief=.61*field(anchor/29.)+.23*field(anchor/10.)+.16*micro;
    float variance=min(7.,width*guiScale*.27)*clamp(finish.w*.5,0.,1.);
    width=min(width+relief*variance/guiScale,min(rectSize.x,rectSize.y)*.5);
    float u = clamp(1.0 + dist/width,0.,1.);
    float edge = smoothstep(0.,1.,u);
    // Match the flat centre with a continuous first derivative.
    float slope = u*u*(2.-u);
    // Give bilinear taps a whole texel of guard space at reduced resolution.
    // The remaining flat interior has a known, wavelength-independent result.
    vec4 ray;
    if (radii.y<0. && -dist > width + variance/guiScale + length(rectSize/max(radii.zw,vec2(1.)))) {
        spectrumDelta=vec4(0.);
        ray=vec4(0.,141.*2.5/255.,11./255.,0.);
    } else ray=traceResult(optics(slope));
    float thickness = max(.2,1.0 + pointer.w*.6);
    vec2 unit = N*texelSize*width*guiScale*thickness;
    vec2 stepIn = unit*lens.x;
    vec2 uv = texCoord - stepIn * max(0.,ray.x-.00184);
    // Original 065e_rt disk and Clear Core. No post-blur of transmitted light.
    vec2 jitter = pixelJitter() * finish.w;
    float spread = max(blurRadius,.5)*(.48+edge*finish.z*.42);
    vec3 transmitted = scene(uv)*2.;
    int taps = int(clamp(framebufferSize.z,1.,4.))*2;
    vec2 axisTap=vec2(cos(jitter.x*.22),sin(jitter.x*.22));
    const mat2 golden=mat2(-.737368879,.675490294,-.675490294,-.737368879);
    for(int i=0;i<8;i++){
        if(i>=taps) break;
        vec2 shift=(axisTap+edge*N*dot(N,axisTap))*texelSize*spread*
            sqrt((float(i)+.5)/float(taps));
        transmitted+=scene(uv+shift)+scene(uv-shift);
        axisTap=golden*axisTap;
    }
    transmitted/=float(2*taps+2);
    vec2 prism = N*texelSize*lens.z*edge*1.6;
    vec3 clear = edge==0. ? texture(OriginalScene,safeUV(uv)).rgb : vec3(texture(OriginalScene,safeUV(uv+prism)).r,
                      texture(OriginalScene,safeUV(uv)).g,
                      texture(OriginalScene,safeUV(uv-prism)).b);
    transmitted=mix(transmitted,clear,clamp(material.w*(1.-edge*.8),0.,1.));
    if(radii.y<0.) {
        // Blend existing Dual Kawase levels by optical path and surface roughness.
        float frost=clamp(finish.z*material.y*.46*ray.y*(.14+.86*edge),0.,.75);
        transmitted=mix(transmitted,texture(FrostLevel,safeUV(uv)).rgb,frost);
    }
    float luma=dot(transmitted,LUMA);
    transmitted=mix(vec3(luma),transmitted,grade.x);
    transmitted=clamp(((transmitted-.5)*grade.y+.5)*grade.z,0.,1.);
    float density=material.x*(.45+tintColor.a)+grade.w*.19*smoothstep(.35,.9,luma);
    vec3 absorption=exp(-density*ray.y*thickness*(vec3(1.65)-tintColor.rgb));
    vec3 shaded=mix(tintColor.rgb,transmitted,absorption);
    vec2 outside=texCoord+unit*edge*(1.12-.72*u);
    vec2 rough=T*texelSize*edge*(1.+material.y*5.);
    vec3 environment=(2.*scene(outside)+scene(outside+rough)+scene(outside-rough))*.25;
    vec3 ghost=scene(texCoord-stepIn*ray.w);
    if(radii.y<0. && edge>.001) {
        ghost.r=scene(texCoord-stepIn*(ray.w+spectrumDelta.z)).r;
        ghost.b=scene(texCoord-stepIn*(ray.w+spectrumDelta.w)).b;
    }
    float fresnel=clamp(ray.z*lens.w,0.,.94);
    shaded=mix(shaded,ghost*absorption,edge*.095*thickness);
    shaded=mix(shaded,environment,fresnel);
    float angle=radians(finish.y);
    float spec=pow(max(0.,dot(normal,vec2(cos(angle),sin(angle)))),5.);
    float depth=max(-dist*guiScale,0.);
    float crest=(depth-1.)/.92;
    float trough=(depth-3.)/1.6;
    vec2 delta=pointer.xy-pixelCoord;
    float cursor=pointer.z*exp(-dot(delta,delta)/630.);
    shaded*=1.-material.z*.46*exp(-trough*trough);
    shaded+=(1.-shaded)*lens.w*((.055+.16*spec+.32*cursor)*exp(-crest*crest)
          + .15*edge*edge*environment + .05*spec*edge);
    shaded+=vec3(.023,.026,.038)*pow(1.-fragCoord.y,3.);

    // All added layers fade out before the flat part of the slab. The
    // direction of the nearest edge is undefined there, even on a capsule.
    if (u > 0.) {
        float power = clamp(finish.w*.5,0.,1.);
        float textureHeight = relief*power;
        float polish = clamp(lens.w,0.,2.);
        vec2 key = vec2(cos(angle),sin(angle));
        vec2 tangent = vec2(-normal.y,normal.x);
        vec2 localSlope = normal + tangent*(micro*power*.065);
        vec3 n = normalize(vec3(localSlope*slope,sqrt(max(.002,1.-slope*slope))));
        float facing = dot(normal,key);
        float counter = pow(max(-facing,0.),4.);
        float grazing = 1.-n.z;
        float radiusPx = max(1.,width*guiScale);
        float strand = clamp(radiusPx/13.,.6,1.);
        float returnLine = bell((depth-1.28)/.73);
        float inner = bell((depth-3.85)/1.21);
        float accent = bell((u-.73-.014*textureHeight)/.078);
        float light = dot(environment,LUMA);
        vec3 pearl = mix(vec3(.74,.87,1.),environment,.24);

        // Key, counter-light and a thin strip reflection. The second light
        // tracks the opposite side, even when the panel is being dragged.
        vec3 key3 = normalize(vec3(key,.42));
        vec3 back3 = normalize(vec3(-key,.18));
        float highlight = glint(n,key3,.23)+.75*glint(n,back3,.16);
        vec2 pos = fragCoord*2.-1.;
        float strip = bell((dot(pos,vec2(-key.y,key.x))-.26)/.37);
        float window = smoothstep(.18,.95,dot(pos,key))*strip;
        float rim = returnLine*(.104+.38*counter+.17*spec)
                  + inner*(.09*spec+.07*counter);
        vec3 radiance = pearl*(rim*(.78+.48*light) + highlight*.42
                         + window*(.10+.19*returnLine)+counter*.061);

        // Anisotropic bloom: extract highlights in the reflection, then
        // stretch them along the edge without washing out details behind it.
        vec2 along = texelSize*T*(1.6+material.y*3.)*strand;
        vec3 a = scene(outside+along), b = scene(outside-along);
        vec3 farA = scene(outside+3.1*along), farB = scene(outside-3.1*along);
        vec3 halo = brightPass(environment)*.36
                  + (brightPass(a)+brightPass(b))*.22
                  + (brightPass(farA)+brightPass(farB))*.10;
        vec3 spill = .5*(scene(outside+unit*.68)+scene(outside+unit*.31));
        float gradient = dot(a-b,LUMA);
        radiance += halo*(.09+.23*returnLine+.11*accent)
                  + spill*spill*(.075+.08*counter)
                  + pearl*abs(gradient)*(.15+.12*micro*power)*grazing;

        // Follow the measured DXR return rather than assuming a fixed pixel
        // shift. Tinted ghosts cross the glass twice; front glints do not.
        vec2 reflectedUV = texCoord-stepIn*ray.w+along*gradient*.52;
        vec2 spectralOffset = texelSize*N*lens.z*(.25+grazing*1.52);
        vec3 rear = splitReflection(reflectedUV, spectralOffset);
        vec3 second = scene(reflectedUV-stepIn*(ray.w-ray.x)*.47);
        vec3 echo = mix(rear,second,.28)*absorption*absorption;
        float reflection = clamp((ray.z+.035)*.72+.05*accent,0.,.26);
        shaded = mix(shaded,echo,reflection*edge*min(polish,1.));

        // Concentrate incident light at the curved shoulder. Difference of
        // neighbouring path lengths provides a stable screen-space flux cue.
        float dx = min(.12,1./radiusPx);
        float slopeChange = abs(optics(min(1.,slope+dx)).y
                              - optics(max(0.,slope-dx)).y)/(2.*dx);
        float flux = slopeChange/(1.+slopeChange);
        vec3 source = scene(uv-unit*.23);
        vec3 prismatic = splitReflection(uv-unit*.13,spectralOffset*1.6);
        vec3 focus = mix(source,prismatic,.54);
        radiance += focus*focus*(.21+.34*flux)*accent;
        radiance += brightPass(prismatic)*(.055+.09*flux)*grazing;

        // Diffraction spikes from isolated hot spots, attenuated on broad
        // bright areas. These follow the scene instead of an animation clock.
        vec2 crossAxis = texelSize*N*(1.6+material.y*3.)*strand;
        vec3 peak = brightPass(scene(outside));
        vec3 horizontal = brightPass(farA)+brightPass(farB);
        vec3 vertical = brightPass(scene(outside+crossAxis))+brightPass(scene(outside-crossAxis));
        float hot = max(0.,dot(peak-.25*(horizontal+vertical),LUMA));
        radiance += (horizontal*.044+vertical*.023)*accent + peak*hot*.29*returnLine;

        // A narrow light leak along the tangent from the illuminated bevel.
        // Taper it on white surfaces, where a dark contour gives better contrast.
        vec3 scatter = (a+b)*.34 + (farA+farB)*.16;
        float backlight = smoothstep(.18,.86,dot(scatter,LUMA));
        radiance += scatter*backlight*(1.-light)*.24*bell((u-.56)/.24);
        float occlusion = smoothstep(.48,.96,light)*material.z;
        shaded *= 1.-occlusion*edge*.18*bell((depth-2.65)/1.07);

        // Localized pointer reflection on the outer face, with cooler secondary glint.
        float pointerSpec = bell(dot(delta,tangent)/12.)*cursor;
        radiance += pointerSpec*(.24*pearl*returnLine+.16*vec3(.49,.74,1.)*inner);

        // Weak iridescence on coated rims and a bevel contact shadow.
        vec3 film = .5+.5*cos(vec3(0.,2.0944,4.1888)+ray.y*9.+textureHeight*.8);
        radiance += film*lens.z*(.024*accent+.042*returnLine)*(.35+light);
        float shade = bell((depth-5.8)/3.2)*material.z*.12
                     + bell((u-.40)/.19)*.064;
        shaded *= 1.-shade*edge*(1.-.6*light);
        // Subpixel brush marks run around the rim. Use the panel's own coordinates
        // so their lighting changes with the scene, without re-seeding each frame.
        float brush = field(vec2(depth*.71,field(anchor/18.)*2.7+17.));
        float stria = field(vec2(depth*1.1+brush*.33,field(anchor/6.)*1.5));
        float ribs = (.72*brush+.28*stria)*power;
        vec3 facet = normalize(n+vec3(tangent*(ribs*.055+gradient*.032),0.));
        vec3 axis3 = normalize(cross(vec3(normal,0.),vec3(0.,0.,1.)));
        axis3=normalize(axis3-facet*dot(axis3,facet));
        vec2 anisotropy=vec2(.49+.12*material.y,.092+.038*ribs+.04*material.y);
        float ribbon=brushed(facet,axis3,key3,anisotropy);
        float returnRibbon=brushed(facet,axis3,back3,anisotropy*vec2(.86,1.42));
        vec3 reflectedLight=mix(pearl,environment,.38);
        radiance+=reflectedLight*(.63*ribbon+.42*returnRibbon);
        // Sliding rectangular softbox and a second, narrow tube reflection.
        vec3 reflectedDir=reflect(vec3(0.,0.,-1.),facet);
        vec2 studio=vec2(dot(reflectedDir.xy,key),dot(reflectedDir.xy,vec2(-key.y,key.x)));
        float panel=bell((studio.x-.87)/.088)*bell((studio.y+pos.x*.23)/.46);
        float tube=bell((studio.x+.79)/.04)*bell((studio.y-pos.y*.21)/.57);
        radiance+=pearl*(panel*.22+tube*.17)*(.68+.32*light);

        // Angle-dependent clear coat, with wavelength-dependent phase change.
        vec3 eta = glassIndex(lens.z);
        vec3 F = dielectric(facet.z,eta);
        vec3 phase = 12.56637*1.38*(.41+.019*ribs+.011*textureHeight)
                   *sqrt(max(0.,1.-(1.-facet.z*facet.z)/1.9044))/vec3(.6563,.5461,.4358);
        vec3 interference=.5+.5*cos(phase);
        vec3 coating= mix(vec3(1.),.58+.76*interference,clamp(.42*lens.z,0.,1.));
        vec3 specEnv = mix(environment,scatter,.36*material.y);
        vec3 correction=clamp((F-vec3(ray.z))*.72,vec3(-.15),vec3(.35));
        shaded+=edge*min(polish,1.)*correction*(specEnv-shaded);
        radiance+=coating*F*(.22+.48*light)*(.31+returnLine);

        // Wavelength-dependent ray travel and lateral aberration are distinct:
        // travel follows the bevel slope, while lateral error grows off axis.
        vec3 offsets=radii.y<0.?vec3(spectrumDelta.x,0.,spectrumDelta.y):pathOffsets(slope,eta,ray.y);
        vec2 lateral=texelSize*vec2(pos.x,-pos.y)*lens.z*edge*.89;
        vec2 redUV=uv-stepIn*offsets.r+lateral;
        vec2 blueUV=uv-stepIn*offsets.b-lateral;
        vec3 refracted=vec3(scene(redUV).r,scene(uv).g,scene(blueUV).b);
        vec3 spectralDelta=refracted-scene(uv);
        shaded+=spectralDelta*absorption*edge*.74;
        vec3 fringe=splitReflection(outside+along*ribs*.34,lateral+spectralOffset);
        radiance+=brightPass(fringe)*(.23*returnLine+.16*inner)*coating;

        // Two scales of anamorphic flare, split-star diffraction and halation.
        vec3 flare=streak(outside,along,spectralOffset);
        vec3 star=streak(outside,(along+crossAxis)*.64,-spectralOffset);
        vec3 warmLeak=vec3(1.,.51,.28)*max(0.,dot(halo-peak,LUMA));
        radiance+=(flare*.31+star*.16+warmLeak*.13)*(accent+returnLine+.14);
        float scratch=smoothstep(.48,.92,abs(ribs))*(.12+hot+gradient*gradient);
        radiance+=pearl*scratch*(.25+.75*highlight);
        // Narrow secondary caustic, shifted by index and local micro-slope.
        vec3 ridge=(vec3(u-.58-.009*ribs)+offsets*.72)*27.;
        vec3 causticLine=exp(-ridge*ridge);
        radiance+=causticLine*brightPass(refracted)*(.14+.24*flux);
        // Optical edge occlusion and an opposing light wrap at the lower lip.
        float lip=bell((depth-2.95-.17*ribs)/.86);
        shaded*=1.-edge*lip*material.z*(.08+.08*backlight);
        radiance+=spill*counter*(.14+.09*ribs)*bell((u-.83)/.11);
        // Tangentially brushed clear coat with sparse imperfections.
        // Cell centres live in material space. Only the illumination moves.
        vec2 cell = local * .33;
        vec2 tile = floor(cell);
        float site = seed(tile+29.);
        vec2 centre = fract(cell)-.5-.24*vec2(site,seed(tile+91.));
        float dotSize = dot(centre,centre);
        float flecks = exp(-dotSize*32.) * smoothstep(.72,.98,site);
        float catchLight = smoothstep(.33,.86,light+hot+.55*highlight);
        vec3 fleckColor=mix(pearl,coating,.45);
        radiance+=fleckColor*flecks*catchLight*power*.47;
        // A faint rake under low-angle lighting. No free-running random time.
        float ridgeMask=bell((depth-6.-ribs)/4.);
        float rake=smoothstep(.35,.91,abs(stria))*ridgeMask*power;
        radiance+=coating*rake*(.045+.15*star+.23*ribbon);
        float polishGrain=seed(floor(local)+71.)-seed(floor(local)+17.);
        shaded+=polishGrain*edge*finish.x/255.*(.19+.28*catchLight);

        // Tinted light piping along the rear surface, integrated at three
        // distances. Oblique rays travel further and lose more energy.
        vec3 passColor=absorption*absorption;
        vec2 walk=stepIn*(ray.w-ray.x);
        vec3 pipeLight=vec3(0.);
        for(int j=1;j<=3;++j) {
            vec2 trail=reflectedUV-walk*(.34*float(j));
            vec2 spreadUV=along*float(j)*.81;
            vec3 bounceColor=.5*(scene(trail+spreadUV)+scene(trail-spreadUV));
            pipeLight+=brightPass(bounceColor)*passColor;
            passColor*=absorption*.58;
        }
        radiance+=pipeLight*(.12*accent+.067*inner+.068*grazing);
        // Diffuse reflected sky is broad along the tangent, narrow in depth.
        float wrap=smoothstep(.06,.68,dot(spill,LUMA));
        float scatterWidth=.24+.075*material.y;
        vec3 wrapColor=mix(spill,halo,.23);
        radiance+=wrapColor*wrap*bell((u-.48)/scatterWidth)*(.047+.073*counter);
        // Limit energy subtraction on dark glass.
        shaded=max(vec3(0.),shaded);

        // Screen blend only the specular energy, preserving deep blacks.
        shaded += (1.-shaded)*(1.-exp(-radiance*polish*edge));
        shaded += (seed(floor(local)+137.)*.34)*finish.x*edge/255.;
    }
    shaded+=jitter.y*finish.x/255.;
    fragColor=vec4(clamp(shaded,0.,1.),coverage*framebufferSize.w);
}
