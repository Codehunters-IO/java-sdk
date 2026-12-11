package io.codehunters.pii.testing;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Finds the classes that can hold a document value: records and classes with an instance field.
 * Kotlin-aware: enums, interfaces, anonymous and synthetic classes, compiler-generated classes
 * ({@code $WhenMappings}, {@code $DefaultImpls}, {@code $Companion}, {@code $$}) and Kotlin {@code
 * object}s (a static {@code INSTANCE} field) are skipped.
 */
public final class ValueHolderScanner {

  private static final List<String> GENERATED_CLASS_MARKERS =
      List.of("$WhenMappings", "$DefaultImpls", "$Companion", "$$");
  private static final String OBJECT_INSTANCE_FIELD = "INSTANCE";

  private final ImportOption[] options;

  private ValueHolderScanner(ImportOption... options) {
    this.options = options.clone();
  }

  /**
   * Scans main classes only, the usual choice for a service's completeness test.
   *
   * @return a scanner that skips test classes
   */
  public static ValueHolderScanner productionClasses() {
    return new ValueHolderScanner(new ImportOption.DoNotIncludeTests());
  }

  /**
   * Scans with exactly the given import options; none imports every class on the classpath.
   *
   * @param options ArchUnit import options to apply
   * @return a scanner applying {@code options}
   */
  public static ValueHolderScanner including(ImportOption... options) {
    return new ValueHolderScanner(options);
  }

  /**
   * Returns the value-holding classes in {@code packages} and their sub-packages.
   *
   * @param packages package names to scan
   * @return the value holders found
   */
  public Set<Class<?>> valueHolders(String... packages) {
    return new ClassFileImporter()
        .withImportOptions(List.of(options)).importPackages(packages).stream()
            .filter(ValueHolderScanner::isValueHolder)
            .map(JavaClass::reflect)
            .collect(Collectors.toUnmodifiableSet());
  }

  private static boolean isValueHolder(JavaClass type) {
    return !type.isEnum()
        && !type.isInterface()
        && !type.isAnonymousClass()
        && !type.getModifiers().contains(JavaModifier.SYNTHETIC)
        && !isGenerated(type)
        && !isKotlinObject(type)
        && type.getFields().stream().anyMatch(field -> !isStatic(field));
  }

  private static boolean isGenerated(JavaClass type) {
    return GENERATED_CLASS_MARKERS.stream().anyMatch(type.getName()::contains);
  }

  private static boolean isKotlinObject(JavaClass type) {
    return type.getFields().stream()
        .anyMatch(field -> field.getName().equals(OBJECT_INSTANCE_FIELD) && isStatic(field));
  }

  private static boolean isStatic(JavaField field) {
    return field.getModifiers().contains(JavaModifier.STATIC);
  }
}
