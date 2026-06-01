package com.simplifyqa.codeeditor;

import com.simplifyqa.pluginbase.codeeditor.annotations.AutoInjectCurrentObject;
import com.simplifyqa.andoidabstract.driver.Element.IQaAndroidElement;
import com.simplifyqa.pluginbase.common.models.Attribute;
import com.simplifyqa.pluginbase.common.models.SqaObject;
import com.simplifyqa.andoidabstract.driver.IQAAndroidDriver;
import com.simplifyqa.pluginbase.codeeditor.annotations.AutoInjectAndroidDriver;
import java.util.List;
import com.simplifyqa.pluginbase.codeeditor.annotations.AutoInjectExecutionLogger;
import com.simplifyqa.pluginbase.plugin.execution.IExecutionLogReporter;
import java.util.logging.Logger;
import com.simplifyqa.pluginbase.codeeditor.annotations.SyncAction;
import com.simplifyqa.pluginbase.common.enums.TechnologyType;
import com.simplifyqa.pluginbase.plugin.annotations.ObjectTemplate;
import java.lang.ProcessBuilder;
import com.simplifyqa.iosabstract.driver.element.IQAiOSElement;
import com.simplifyqa.iosabstract.driver.IQAiOSDriver;
import com.simplifyqa.pluginbase.codeeditor.annotations.AutoInjectIOSDriver;
import com.simplifyqa.pluginbase.codeeditor.annotations.AutoInjectWebDriver;
import com.simplifyqa.abstraction.driver.IQAWebDriver;
import java.io.File;
import java.util.LinkedHashSet;
import com.simplifyqa.pluginbase.argument.IArgument;
import java.util.Set;
import com.simplifyqa.android.driver.element.search.FindBy;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

public class AdriodClass {
  @AutoInjectAndroidDriver
  private IQAAndroidDriver androidDriver;
  
  @AutoInjectIOSDriver
  private IQAiOSDriver iOsDriver;

  @AutoInjectWebDriver
  private IQAWebDriver webDriver;
  
  private static final Logger log = Logger.getLogger(SampleClass.class.getName());
  
  @AutoInjectCurrentObject
  private SqaObject currentStepObject;
  
  @AutoInjectExecutionLogger
  private IExecutionLogReporter logReporter;
  
  public String getObjectProperty(String name) {
    try {
      List<Attribute> attributes = this.currentStepObject.attributes();
      for (Attribute attribute : attributes) {
        if (attribute.name().equalsIgnoreCase(name))
          return attribute.value(); 
      } 
    } catch (Exception e) {
      this.webDriver.getExecutionLogReporter().error(e.toString());
    } 
    return null;
  }
  
  @SyncAction(uniqueId = "get dates and store in excel", groupName = "Custom", objectTemplate = @ObjectTemplate(name = TechnologyType.ANDROID, description = "Get dates and store the date in excel"), objectRequired = true)
    public boolean captureDatesAndWriteToExcel(String filePath) {

        Set<String> allValues = new LinkedHashSet<>();
        try {
    
            int stableScrolls = 0;
            int previousSize = 0;
    
            while (stableScrolls < 3) {
    
            
                List<IQaAndroidElement> elements =
                        androidDriver.findElements(currentStepObject);
    
                log.info("Visible elements: " + elements.size());
    
                for (IQaAndroidElement el : elements) {
    
                    String textValue = el.getText();
    
                    if (textValue == null || textValue.trim().isEmpty()) {
                        textValue = String.valueOf(el.getAttribute("text"));
                    }
    
                    if (textValue != null &&
                            !textValue.equals("null") &&
                            !textValue.trim().isEmpty()) {
    
                        allValues.add(textValue.trim());
                    }
                }
                if (allValues.size() == previousSize) {
                    stableScrolls++;
                } else {
                    stableScrolls = 0;
                }
                previousSize = allValues.size();
                scrollDownUsingADB();
            }
            log.info("Total unique values captured: " + allValues.size());
    
    
            File file = new File(filePath);
            File parentDir = file.getParentFile();
    
            if (parentDir != null && !parentDir.exists()) {
                parentDir.mkdirs();
            }
    
            Workbook workbook;
            Sheet sheet;
    
            if (file.exists()) {
                FileInputStream fis = new FileInputStream(file);
                workbook = new XSSFWorkbook(fis);
                sheet = workbook.getNumberOfSheets() > 0
                        ? workbook.getSheetAt(0)
                        : workbook.createSheet("Captured Data");
            } else {
                workbook = new XSSFWorkbook();
                sheet = workbook.createSheet("Captured Data");
            }
    
            int rowNum = sheet.getPhysicalNumberOfRows();
    
            for (String value : allValues) {
                Row row = sheet.createRow(rowNum++);
                row.createCell(0).setCellValue(value);
            }
    
            FileOutputStream fos = new FileOutputStream(file);
            workbook.write(fos);
            workbook.close();
            fos.close();
    
            return true;
    
        } catch (Exception e) {
            log.info("Capture failed: " + e.getMessage());
            return false;
        }
    }
    private void scrollDownUsingADB() {
        try {
    
            String command = "adb shell input swipe 500 1600 500 400 300";
    
            ProcessBuilder pb = new ProcessBuilder(command.split(" "));
            pb.start();
    
            Thread.sleep(800);
    
        } catch (Exception e) {
            log.info("Scroll failed: " + e.getMessage());
        }
    }
    
   
@SyncAction(uniqueId = "calculate average multiply",groupName = "Custom",objectTemplate = @ObjectTemplate(name = TechnologyType.GENERIC,description = "Calculate ((num1+num2)/2) * num3"),objectRequired = false)
public boolean calculateAverageMultiply(String num1, String num2, String num3,IArgument convertedCurrency) {
 try {
    double value1 = parseCurrency(num1);
    double value2 = parseCurrency(num2);
    double value3 = parseCurrency(num3);
    double result = (value1 + value2) / 2;
    double finalValue = result * value3;
    logReporter.info("Value1 : " + value1);
    logReporter.info("Value2 : " + value2);
    logReporter.info("Value3 : " + value3);
    logReporter.info("Result ((num1+num2)/2) : " + result);
    logReporter.info("Final Value : " + finalValue);
    convertedCurrency.updateValue(String.valueOf(finalValue));
    return true;
} catch (Exception e) {
    logReporter.info("Calculation failed: " + e.getMessage());
    return false;
}
}
@SyncAction(uniqueId = "sum currency values",groupName = "Custom",objectTemplate = @ObjectTemplate(name = TechnologyType.GENERIC,description = "Add multiple currency values"),objectRequired = false)
public boolean sumCurrencyValues(IArgument finalValueArgument, String... values) {
try {
    double total = 0;
    for (String value : values) {
        double cleanedValue = parseCurrency(value);
        total += cleanedValue;
        logReporter.info("Parsed value: " + cleanedValue);
    }
    logReporter.info("Total Sum: " + total);
    java.text.DecimalFormat df = new java.text.DecimalFormat("#,##0.00");
    String formattedTotal = df.format(total);
    logReporter.info("Formatted Total: " + formattedTotal);
    finalValueArgument.updateValue(formattedTotal);
    return true;
} catch (Exception e) {
    logReporter.info("Sum calculation failed: " + e.getMessage());
    return false;
}
}
private double parseCurrency(String value) {
if (value == null || value.trim().isEmpty())
    return 0;
String cleaned = value
        .replace(",", "")
        .replaceAll("[A-Za-z]", "")
        .trim();
return Double.parseDouble(cleaned);
}


@SyncAction(uniqueId = "Recent_Transactions_IOS",groupName = "Custom",objectTemplate = @ObjectTemplate(name = TechnologyType.IOS,description = "Count of the recent transactions"),objectRequired = false)
  public boolean getRecentTransactionCountIOS(String customXpath, IArgument elementsCount){
    List<IQAiOSElement> allTextViews =iOsDriver.findElements(com.simplifyqa.ios.element.Search.FindBy.xpath(customXpath));
    int totalTextViews = allTextViews.size();
    logReporter.info("Elements Size: "+allTextViews.size());
    int transactionCount = totalTextViews;
    elementsCount.updateValue(String.valueOf(transactionCount));
  return true;
}

@SyncAction(uniqueId = "Recent Transactions",groupName = "Custom",objectTemplate = @ObjectTemplate(name = TechnologyType.ANDROID,description = "Count of the recent transaction details"),objectRequired = false)
public boolean getRecentTransactionCount(String xpath, IArgument elementsCount) {
List<IQaAndroidElement> allTextViews = androidDriver.findElements(FindBy.xpath(xpath));
    int totalTextViews = allTextViews.size();
    logReporter.info("Elements Size:"+allTextViews.size());
    int transactionCount = totalTextViews / 4;
    elementsCount.updateValue(String.valueOf(transactionCount));
    logReporter.info("Elements count:"+elementsCount);
    return true;
}
}
