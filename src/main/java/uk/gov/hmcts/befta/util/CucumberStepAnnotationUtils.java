package uk.gov.hmcts.befta.util;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.annotation.Annotation;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.regex.Pattern;

public final class CucumberStepAnnotationUtils {

    private static final Logger logger = LoggerFactory.getLogger(CucumberStepAnnotationUtils.class);

    private static final String [] SUFFIXES = {"", ",", "."};
    private static final Pattern TRAILING_PUNCTUATION = Pattern.compile("[,.]$");

    private CucumberStepAnnotationUtils() {
    }

    public static void injectCommonSyntacticFlexibilitiesIntoStepDefinitions(Class<?> testClass) {
        try {
            for (Method method : testClass.getDeclaredMethods()) {
                for (Annotation annotation : method.getDeclaredAnnotations()) {
                    switch (annotation) {
                        case Given given -> replaceSingle(method, given, Given.class, Given.Givens.class);
                        case Given.Givens givens -> replaceRepeater(method, givens, Given.class, Given.Givens.class);
                        case When when -> replaceSingle(method, when, When.class, When.Whens.class);
                        case When.Whens whens -> replaceRepeater(method, whens, When.class, When.Whens.class);
                        case Then then -> replaceSingle(method, then, Then.class, Then.Thens.class);
                        case Then.Thens thens -> replaceRepeater(method, thens, Then.class, Then.Thens.class);
                        default -> {
                        }
                    }
                }
            }
        } catch (ReflectiveOperationException e) {
            logger.error("Error occurred when adjusting cucumber step annotations.", e);
        }
    }

    private static <A extends Annotation, C extends Annotation> void replaceSingle(
            Method method, A annotation, Class<A> elementClass, Class<C> containerClass)
            throws ReflectiveOperationException {
        C container = createContainer(containerClass, elementClass,
                                      createVariations(annotation, elementClass));
        replaceAnnotations(method, container, containerClass, elementClass);
    }

    private static <A extends Annotation, C extends Annotation> void replaceRepeater(
            Method method, C container, Class<A> elementClass, Class<C> containerClass)
            throws ReflectiveOperationException {
        Object originalElements = containerClass.getMethod("value").invoke(container);
        A[] repeatedElements = (A[]) originalElements;
        A[] expandedElements = (A[]) Array.newInstance(elementClass, repeatedElements.length * 3);

        for (int i = 0; i < repeatedElements.length; i++) {
            A[] variations = createVariations(repeatedElements[i], elementClass);
            System.arraycopy(variations, 0, expandedElements, i * 3, variations.length);
        }

        replaceAnnotations(method, createContainer(containerClass, elementClass, expandedElements),
                           containerClass, null);
    }

    @SuppressWarnings("unchecked")
    private static <A extends Annotation> A[] createVariations(A annotation, Class<A> elementClass)
            throws ReflectiveOperationException {
        String value = (String) elementClass.getMethod("value").invoke(annotation);
        String baseValue = TRAILING_PUNCTUATION.matcher(value).replaceFirst("");
        A[] variations = (A[]) Array.newInstance(elementClass, 3);

        for (int i = 0; i < SUFFIXES.length; i++) {
            variations[i] = createElement(elementClass, baseValue + SUFFIXES[i]);
        }
        return variations;
    }

    @SuppressWarnings("unchecked")
    private static <A extends Annotation> A createElement(Class<A> elementClass, String value) {
        return (A) Proxy.newProxyInstance(
            elementClass.getClassLoader(),
            new Class<?>[]{elementClass},
            (proxy, method, args) -> {
                if ("annotationType".equals(method.getName())) {
                    return elementClass;
                }
                if ("value".equals(method.getName())) {
                    return value;
                }
                return method.getDefaultValue();
            });
    }

    @SuppressWarnings("unchecked")
    private static <A extends Annotation, C extends Annotation> C createContainer(
            Class<C> containerClass, Class<A> elementClass, A[] elements) {
        return (C) Proxy.newProxyInstance(
            containerClass.getClassLoader(),
            new Class<?>[]{containerClass},
            (proxy, method, args) -> {
                if ("annotationType".equals(method.getName())) {
                    return containerClass;
                }
                if ("value".equals(method.getName())) {
                    return elements;
                }
                return method.getDefaultValue();
            });
    }

    @SuppressWarnings("unchecked")
    private static void replaceAnnotations(Method method, Annotation annotation,
                                           Class<? extends Annotation> classToPut,
                                           Class<? extends Annotation> classToRemove)
            throws ReflectiveOperationException {
        Field declaredAnnotations = method.getClass().getSuperclass()
                                          .getDeclaredField("declaredAnnotations");
        if (!declaredAnnotations.trySetAccessible()) {
            throw new IllegalAccessException("Unable to access declaredAnnotations");
        }

        Map<Class<? extends Annotation>, Annotation> annotations =
            (Map<Class<? extends Annotation>, Annotation>) declaredAnnotations.get(method);
        if (classToRemove != null) {
            annotations.remove(classToRemove);
        }
        annotations.put(classToPut, annotation);
    }
}
